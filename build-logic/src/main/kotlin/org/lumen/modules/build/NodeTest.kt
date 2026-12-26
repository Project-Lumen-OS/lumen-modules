// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * The tests of a service for Node (test/NAME.test.js in its folder), with the test runner of Node itself. They run with the Node of this computer, or else in the image that the service is
 * made of (NODE_IMAGE of its Dockerfile), without network and over the sources read only. With neither of them the task says SKIP; where [needed] is set that is an error.
 */
@DisableCachingByDefault(because = "it takes some seconds")
abstract class NodeTest : DefaultTask() {
    @get:Internal abstract val root: DirectoryProperty
    /** The folder of the service in this repository. */
    @get:Input abstract val service: Property<String>
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Input abstract val needed: Property<Boolean>
    @get:OutputFile abstract val report: RegularFileProperty

    init {
        // a test that was left out is no answer for the next time
        outputs.upToDateWhen { report.get().asFile.let { it.isFile && !it.readText().startsWith(SKIP) } }
    }

    @TaskAction
    fun test() {
        val folder = root.dir(service).get().asFile
        val tests = (File(folder, "test").list() ?: emptyArray()).filter { it.endsWith(".test.js") }.sorted().map { "test/$it" }
        if (tests.isEmpty()) throw GradleException("${service.get()}/test has no NAME.test.js")
        val command = listOf("node", "--test") + tests
        val version = said("node", "--version")?.let { Regex("v(\\d+)").find(it) }?.groupValues?.get(1)?.toInt() ?: 0
        val out = when {
            version >= OLDEST -> run(command, folder)
            said("docker", "info") != null -> run(inTheImage(folder) + command, folder)
            needed.get() -> throw GradleException("the tests of ${service.get()} need Node $OLDEST or newer, or Docker")
            else -> "$SKIP the tests of ${service.get()}: this computer has neither Node $OLDEST nor Docker"
        }
        report.get().asFile.apply { parentFile.mkdirs() }.writeText(out + "\n")
        logger.lifecycle(out.lineSequence().filter { it.startsWith(SKIP) || Regex("\\W*(tests|pass|fail) \\d+").matches(it) }.joinToString(", ") { it.trim('#', 'ℹ', ' ') })
    }

    /** Nothing of the computer but the sources, and nobody in it may write or become more than he is. */
    private fun inTheImage(folder: File): List<String> {
        val image = Regex("(?m)^ARG NODE_IMAGE=(\\S+)").find(File(folder, "Dockerfile").readText())?.groupValues?.get(1) ?: throw GradleException("${service.get()}/Dockerfile names no NODE_IMAGE")
        val user = "${said("id", "-u")?.trim()}:${said("id", "-g")?.trim()}"
        return listOf("docker", "run", "--rm", "--network", "none", "--read-only", "--cap-drop", "ALL", "--security-opt", "no-new-privileges:true", "--tmpfs", "/tmp:size=64m", "--user", user,
            "-v", "${root.get().asFile.path}:/src:ro", "-w", "/src/${service.get()}", image)
    }

    private fun run(command: List<String>, folder: File): String {
        val log = File(temporaryDir, "said.txt")
        val process = ProcessBuilder(command).directory(folder).redirectErrorStream(true).redirectOutput(log).start()
        val ended = process.waitFor(LIMIT_MIN, TimeUnit.MINUTES)
        if (!ended) process.destroyForcibly().waitFor()
        val out = log.readText()
        if (!ended || process.exitValue() != 0) throw GradleException("the tests of ${service.get()} are red" + (if (ended) "" else ", they find no end") + ":\n$out")
        return out
    }

    /** What a program answers, null if it is not here or does not work. */
    private fun said(vararg command: String): String? = try {
        val process = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val out = process.inputStream.readBytes().toString(Charsets.UTF_8)
        if (process.waitFor() == 0) out else null
    } catch (e: IOException) { null }

    private companion object {
        const val SKIP = "SKIP"
        /** The first Node with the test runner as these tests use it. */
        const val OLDEST = 20
        const val LIMIT_MIN = 5L
    }
}
