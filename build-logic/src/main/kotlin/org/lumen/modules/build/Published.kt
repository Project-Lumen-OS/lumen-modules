// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.util.zip.ZipFile

/**
 * apps/core/lumen-module-api/published.tsv of lumen-os: what each version of a module that the Store has given out says to Lumen Core. The tests of Core there ask for every word of it, so
 * no change of the protocol breaks a package that is on somebody's projector and that nobody builds any more. `storeDraft` writes the file with the rows of the new versions.
 */
internal object Published {
    const val FILE = "apps/core/lumen-module-api/published.tsv"
    const val PROTOCOL = "apps/core/lumen-module-api/src/org/lumen/moduleapi/CoreProtocol.java"
    private const val OWN = "org/lumen/moduleapi/CoreProtocol"
    private val WORD = Regex("\\b[A-Z][A-Z_0-9]* = \"([^\"]+)\"")

    /** The row of one version: the operations of [table] (levels.tsv) that the finished classes in [jar] name, and the other words of the [protocol] (the text of CoreProtocol.java). */
    fun row(id: String, version: String, jar: File, table: List<String>, protocol: String): String {
        val classes = ZipFile(jar).use { zip -> zip.entries().asSequence().filter { it.name.endsWith(".class") }.map { ClassWords(zip.getInputStream(it).readBytes()) }.toList() }
        val words = WORD.findAll(protocol).map { it.groupValues[1] }.toSet()
        val said = classes.filter { it.name != OWN }.flatMapTo(sortedSetOf()) { one -> one.words + one.methods.values.flatMap { it.words } }
        val operations = table.filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore('\t') }.toSet()
        return listOf(id, version, said.filter { it in operations }.joinToString(" "), said.filter { it in words && it !in operations }.joinToString(" ")).joinToString("\t")
    }

    /** [now] with [rows], each behind the last one of its module. A version that is there already stays as it was published. */
    fun with(now: List<String>, rows: List<String>): List<String> = rows.fold(now) { all, row ->
        val (id, version) = row.split('\t')
        val same = all.withIndex().filter { (_, line) -> line.substringBefore('\t') == id }
        if (same.any { (_, line) -> line.split('\t')[1] == version }) all else (same.lastOrNull()?.index?.plus(1) ?: all.size).let { at -> all.take(at) + row + all.drop(at) }
    }
}
