// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.io.StringWriter
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.tools.ToolProvider
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.FileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** One thing that is wrong on purpose: in [file] each first text becomes the second one, and a test must see it. */
internal class Fault(val file: String, val why: String, val changes: List<Pair<String, String>>) {
    /** The broken text. Each first text stands in it exactly once, or the row is out of date. */
    fun plant(text: String): String = changes.fold(text) { now, (old, new) ->
        val times = now.split(old).size - 1
        require(times == 1) { "stands $times times in $file: $old" }
        now.replace(old, new)
    }

    companion object {
        /**
         * The table: `== FILE`, below it for each fault a line that says what is wrong, the lines that go with `-` and those that come in their place with `+`. Such a text may begin and
         * end in the middle of a line of the file. Several pairs belong to one fault. `#` begins a comment. It is the table of the planted faults of Lumen OS.
         */
        fun read(lines: List<String>): List<Fault> {
            val all = mutableListOf<Fault>()
            var file = ""
            var why = ""
            val changes = mutableListOf<Pair<MutableList<String>, MutableList<String>>>()
            fun end() {
                if (changes.isNotEmpty()) all += Fault(file, why, changes.map { (old, new) -> old.joinToString("\n") to new.joinToString("\n") })
                changes.clear()
            }
            for (line in lines) when {
                line.startsWith("-") -> { if (changes.isEmpty() || changes.last().second.isNotEmpty()) changes += mutableListOf<String>() to mutableListOf(); changes.last().first += line.drop(1) }
                line.startsWith("+") -> changes.last().second += line.drop(1)
                line.startsWith("== ") -> { end(); file = line.drop(3).trim() }
                line.isNotBlank() && !line.startsWith("#") -> { end(); why = line }
            }
            end()
            return all
        }
    }
}

/** One set of tests as Gradle compiles and runs it: the tests, the sources of what they name, the class paths, and what its JVM is told. */
internal class FaultySet(val tests: FileCollection, val from: FileCollection, val compileWith: FileCollection, val classes: FileCollection, val runWith: FileCollection,
                         val words: Map<String, String>, val android: FileCollection?)

/**
 * Whether the tests of a module see a fault. Each row of test/faults.txt is planted alone: a broken class is compiled anew with the tests and all that they name, any other file is given
 * to them by ModuleFiles, and they run in a JVM of their own until it is known. A fault that no test sees fails the task, and so does one whose text the file does not have any more.
 */
@DisableCachingByDefault(because = "its report is only for the reader")
abstract class PlantedFaults : DefaultTask() {
    @get:Internal abstract val root: Property<File>
    @get:Internal abstract val lumenOs: Property<File>
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val table: RegularFileProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val read: ConfigurableFileCollection
    @get:Classpath abstract val console: ConfigurableFileCollection
    @get:Input abstract val only: Property<String>
    @get:Input abstract val options: ListProperty<String>
    @get:Internal abstract val threads: Property<Int>
    @get:Internal abstract val words: MapProperty<String, String>
    @get:OutputFile abstract val report: RegularFileProperty
    private val sets = mutableListOf<FaultySet>()

    internal fun asks(set: FaultySet) {
        sets += set
        read.from(set.tests, set.from, set.compileWith)
    }

    @TaskAction
    fun plant() {
        val faults = Fault.read(table.get().asFile.readLines()).filter { only.get() in "${it.file} ${it.why}" }
        if (faults.isEmpty()) throw GradleException("no fault of ${table.get().asFile} has the words '${only.get()}'")
        temporaryDir.deleteRecursively()
        val pool = Executors.newFixedThreadPool(threads.get().coerceIn(1, faults.size))
        val said = try {
            faults.mapIndexed { at, fault -> pool.submit(Callable { ask(fault, File(temporaryDir, "$at")) }) }.map { it.get() }
        } finally { pool.shutdownNow() }
        val open = said.count { !it.startsWith("seen") }
        val text = (said + "${faults.size} faults planted, $open not seen").joinToString("\n", postfix = "\n")
        report.get().asFile.apply { parentFile.mkdirs() }.writeText(text)
        logger.lifecycle(text)
        if (open > 0) throw GradleException("$path: $open of ${faults.size} faults are not seen, see UNSEEN, STALE and BROKEN above")
    }

    /** What the tests say about one fault. */
    private fun ask(fault: Fault, place: File): String {
        val own = "${words.get().getValue("lumen.module")}/${fault.file}"
        val name = if (File(root.get(), own).isFile) own else fault.file.removePrefix("/")
        val file = File(root.get(), name).takeIf { it.isFile } ?: File(lumenOs.get(), name)
        if (!file.isFile) return "STALE  ${fault.why}: there is no file ${fault.file}"
        val broken = try { fault.plant(file.readText()) } catch (e: IllegalArgumentException) { return "STALE  ${fault.why}: ${e.message}" }
        var asked = 0
        try {
            for ((at, set) in sets.withIndex()) {
                val java = name.endsWith(".java")
                val copy = if (java) File(place, "src/${name.substringAfter("/src/")}") else File(place, "file/${file.name}")
                copy.parentFile.mkdirs()
                copy.writeText(broken)
                var classes = set.classes.files.toList()
                if (java) {
                    val out = File(place, "classes$at")
                    compile(set, File(place, "src"), out)?.let { return "BROKEN ${fault.why}: it does not compile, so it asks no test: $it" }
                    if (!File(out, name.substringAfter("/src/").removeSuffix(".java") + ".class").isFile) continue      // these tests do not have the class
                    classes = listOf(out)
                }
                asked++
                red(set, classes, if (java) null else "$name=${copy.path}", File(place, "said$at"))?.let { return "seen   ${fault.why}  ($it)" }
            }
        } finally { place.deleteRecursively() }
        return "UNSEEN ${fault.file}: ${fault.why}" + if (asked == 0) ", no test has the class" else ""
    }

    /** Compiles the tests with the broken source before the others. The first fault of the compiler, or null. */
    private fun compile(set: FaultySet, broken: File, out: File): String? {
        out.mkdirs()
        val compiler = ToolProvider.getSystemJavaCompiler()
        val faults = StringWriter()
        val from = (listOf(broken) + set.from.files).joinToString(File.pathSeparator) { it.path }
        val with = set.compileWith.files.joinToString(File.pathSeparator) { it.path }
        val good = compiler.getStandardFileManager(null, null, Charsets.UTF_8).use { files ->
            compiler.getTask(faults, files, null, options.get() + listOf("-encoding", "UTF-8", "-d", out.path, "-sourcepath", from, "-classpath", with), null,
                files.getJavaFileObjectsFromFiles(set.tests.files.filter { it.extension == "java" })).call()
        }
        return if (good) null else faults.toString().lineSequence().firstOrNull { "error:" in it }?.substringAfterLast('/') ?: faults.toString()
    }

    /** The first thing that a test says against it, or null when all of them are green. */
    private fun red(set: FaultySet, classes: List<File>, broken: String?, log: File): String? {
        val told = words.get() + set.words + listOfNotNull(set.android?.let { "robolectric.dependency.dir" to it.singleFile.parent }, broken?.let { "lumen.broken" to it }, "java.io.tmpdir" to log.parent)
        val path = classes + (set.runWith - set.classes).files + console.files
        val process = ProcessBuilder(listOf(File(System.getProperty("java.home"), "bin/java").path, "-Xmx512m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1") + told.map { "-D${it.key}=${it.value}" } +
            listOf("-cp", path.joinToString(File.pathSeparator) { it.path }, "org.junit.platform.console.ConsoleLauncher", "execute", "--disable-banner", "--disable-ansi-colors", "--details=none",
                "--fail-if-no-tests", "--include-classname=.*Test", "--scan-classpath=${classes.joinToString(File.pathSeparator) { it.path }}"))
            .directory(File(root.get(), words.get().getValue("lumen.module"))).redirectErrorStream(true).redirectOutput(log).start()
        if (!process.waitFor(LIMIT_S, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor()
            return "the tests find no end"
        }
        val lines = log.readLines()
        return when (process.exitValue()) {
            0 -> null
            1 -> lines.firstOrNull { it.trim().startsWith("=> ") }?.trim()?.removePrefix("=> ")?.substringAfter(": ")?.removeSuffix(" ==> expected: <true> but was: <false>")?.take(160) ?: "red"
            else -> throw GradleException("the tests did not start:\n${lines.takeLast(20).joinToString("\n")}")
        }
    }

    private companion object {
        /** The tests of a module take some seconds. Only a fault that makes a loop endless reaches this. */
        const val LIMIT_S = 180L
    }
}
