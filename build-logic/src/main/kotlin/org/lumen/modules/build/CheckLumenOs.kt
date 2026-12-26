// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.io.StringWriter
import javax.tools.ToolProvider
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** A task that asks the classes of Lumen OS itself about these modules. */
@DisableCachingByDefault(because = "it asks another repository")
abstract class LumenOsTask : DefaultTask() {
    @get:Internal abstract val root: Property<File>
    @get:Internal abstract val lumenOs: Property<File>

    /** Compiles our [checks] (checks/NAME.java) with [sources] of Lumen OS, and runs [main] with [words]. */
    internal fun ask(checks: List<String>, sources: List<File>, main: String, vararg words: String) {
        val place = lumenOs.get()
        val classes = File(temporaryDir, "classes").apply { deleteRecursively(); mkdirs() }
        // every shared part: the compiler takes out of them only what the sources name
        val parts = listOf(File(place, "apps/store")) + File(place, "apps/core").listFiles().orEmpty().sorted()
        val path = parts.map { File(it, "src") }.filter { it.isDirectory }.joinToString(File.pathSeparator)
        val faults = StringWriter()
        val good = ToolProvider.getSystemJavaCompiler().run {
            val files = getStandardFileManager(null, null, null)
            getTask(faults, files, null, listOf("-nowarn", "-proc:none", "-d", classes.path, "-sourcepath", path), null,
                files.getJavaFileObjectsFromFiles(checks.map { File(root.get(), "checks/$it.java") } + sources)).call()
        }
        if (!good) throw GradleException("the checks do not compile with this Lumen OS:\n$faults")
        run(main.substringAfterLast('.'), root.get(), File(System.getProperty("java.home"), "bin/java").path, "-cp", classes.path, main, *words)
    }

    internal fun run(name: String, where: File, vararg words: String) {
        val process = ProcessBuilder(*words).directory(where).redirectErrorStream(true).apply { environment()["JAVA_HOME"] = System.getProperty("java.home") }.start()
        process.outputStream.close()
        process.inputStream.bufferedReader().forEachLine { if (!it.startsWith("ok ")) logger.lifecycle(it) }
        if (process.waitFor() != 0) throw GradleException("$name is red, see the lines above")
    }
}

/** `checkLumenOs`: the menus of every model and the Store's own rules, asked about these modules (checks/PlacesTest.java, checks/StoreArtTest.java). */
@DisableCachingByDefault(because = "it runs the build of another repository, which knows by itself what is new")
abstract class CheckLumenOs : LumenOsTask() {
    @get:Internal abstract val update: Property<Boolean>

    @TaskAction
    fun check() {
        val place = lumenOs.get()
        run("appReports of lumen-os", place, "./gradlew", "--no-daemon", "--console=plain", "--quiet", "appReports")
        val menu = "apps/core/lumen-menu/src/org/lumen/menu"
        val modules = File(root.get(), "apps/modules").path
        ask(listOf("PlacesTest"), listOf(menu, "$menu/utils").flatMap { File(place, it).listFiles { file -> file.extension == "java" }.orEmpty().toList() }, "org.lumen.menu.PlacesTest",
            File(place, "build/gradle/app-reports/models").path, modules, File(root.get(), "checks/places.txt").path, *(if (update.get()) arrayOf("--update") else emptyArray()))
        ask(listOf("StoreArtTest"), listOf(File(place, "apps/store/src/org/lumen/store/Catalog.java")), "org.lumen.store.StoreArtTest", modules)
    }
}
