// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import org.gradle.api.GradleException

/** Runs a program to its end and gives what it said, line by line to [hear] too. Whatever it calls finds the Java of this build. One that fails fails the build with its words. */
internal fun command(words: List<String>, where: File? = null, java: File = File(System.getProperty("java.home")), hear: (String) -> Unit = {}): String {
    val process = ProcessBuilder(words).directory(where).redirectErrorStream(true).apply {
        environment()["JAVA_HOME"] = java.path
        environment()["PATH"] = listOf(File(java, "bin").path, System.getenv("PATH").orEmpty()).joinToString(File.pathSeparator)
    }.start()
    process.outputStream.close()
    val said = process.inputStream.bufferedReader().lineSequence().onEach(hear).joinToString("\n")
    if (process.waitFor() != 0) throw GradleException("${File(words[0]).name} ${words.getOrElse(1) { "" }} failed:\n$said")
    return said
}
