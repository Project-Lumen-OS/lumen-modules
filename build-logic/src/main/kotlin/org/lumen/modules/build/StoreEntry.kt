// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import groovy.json.JsonException
import groovy.json.JsonSlurper
import java.io.File

/**
 * What a module says of itself for the catalog of Lumen Store: store/entry.json in its folder, and the texts of its version in CHANGELOG.md. A module without the
 * file is not in the Store. The package gives the rest: its name, version, rows, and the level of Lumen Core.
 *
 *   category, icon     the tab of the Store and the sign on the tile (a name of apps/core/lumen-icons without lumen_ic_)
 *   level              optional, or tester or developer for one that only named projectors see
 *   developer          who has made it, if not Lumen
 *   models             the projectors that it is for: codes (g0111), or the name of a Lumen Core recipe of lumen-os (host: the MT9681 models, core: the RS 20 line, T10) for those of its
 *                      models that the catalog brings a Core to
 *   name, summary      texts by language, English and Russian at least
 *   core               {"level": 13, "why": "..."}: a repair in Lumen Core that the module cannot do without, though it does not show in what it calls
 */
internal class StoreEntry(private val where: String, private val said: Map<*, *>) {
    val category: String = word("category", Regex("picture|sound|3d|control|system|other"))
    val icon: String = word("icon", Regex("[a-z0-9][a-z0-9_]{0,39}"))
    val level: String = word("level", Regex("optional|additional|tester|developer"))
    val developer: String = if ("developer" in said) word("developer", Regex(".{1,60}")) else "Lumen"
    val models: List<String> = (said["models"] as? List<*>)?.map { "$it" }.orEmpty()
    val name: Map<String, String> = texts("name", said["name"])
    val summary: Map<String, String> = texts("summary", said["summary"])
    val core: CoreLevel? = (said["core"] as? Map<*, *>)?.let { row ->
        need(row.keys == setOf("level", "why") && row["level"] is Int && "${row["why"]}".length > 10, "core has a level and a why")
        CoreLevel(row["level"] as Int, "${row["why"]}")
    }

    init {
        val strange = said.keys - setOf("category", "icon", "level", "developer", "models", "name", "summary", "core")
        need(strange.isEmpty(), "nobody reads $strange")
        need(models.isNotEmpty() && models.toSet().size == models.size, "models names each of them once")
        need("core" !in said || core != null, "core is no object")
    }

    private fun need(good: Boolean, what: String) = require(good) { "$where: $what" }
    private fun word(key: String, form: Regex): String = "${said[key] ?: ""}".also { need(form.matches(it), "$key is not \"$it\"") }

    private fun texts(key: String, value: Any?): Map<String, String> = (value as? Map<*, *>).orEmpty().entries.associate { "${it.key}" to "${it.value}" }.also { texts(where, key, it) }

    companion object {
        const val FILE = "store/entry.json"

        /** The entry of the module in [folder], null when it is not for the Store. */
        fun of(folder: File): StoreEntry? {
            val file = File(folder, FILE)
            if (!file.isFile) return null
            val said = try { JsonSlurper().parse(file, "UTF-8") } catch (e: JsonException) { throw IllegalArgumentException("${folder.name}/$FILE: ${e.message}", e) }
            return StoreEntry("${folder.name}/$FILE", said as? Map<*, *> ?: throw IllegalArgumentException("${folder.name}/$FILE is no object"))
        }

        /** The rules of the Store for texts: it refuses a catalog with a text of more than 400 UTF-16 units. And ours: both languages, no long dashes. */
        fun texts(where: String, key: String, all: Map<String, String>) {
            require("en" in all && "ru" in all) { "$where: $key needs English and Russian" }
            for ((language, text) in all) {
                require(Regex("[a-z]{2}(-r[A-Z]{2})?").matches(language)) { "$where: $key has the language $language. The Store writes pt-rBR" }
                require(text.isNotBlank() && text.length <= MOST) { "$where: $key in $language has ${text.length} characters, and the Store takes 1 to $MOST" }
                require(text.none { it in "\u2013\u2014" }) { "$where: $key in $language has a long dash" }
            }
        }

        const val MOST = 400

        /**
         * What the Store says about [version]: the table below `## What the Store says about VERSION` in CHANGELOG.md, one row `| language | text |` for each language.
         * Null when there is no such head.
         */
        fun changes(folder: File, version: String): Map<String, String>? {
            val file = File(folder, "CHANGELOG.md")
            if (!file.isFile) return null
            val lines = file.readLines()
            val head = lines.indexOf("## What the Store says about $version")
            if (head < 0) return null
            return lines.drop(head + 1).takeWhile { !it.startsWith("## ") }.mapNotNull { ROW.matchEntire(it)?.destructured }
                .associate { (language, text) -> language.replace(Regex("-([A-Z]{2})$"), "-r$1") to text.trim() }
                .also { texts("${folder.name}/CHANGELOG.md", "the text about $version", it) }
        }

        private val ROW = Regex("\\| ([a-z]{2}(?:-[A-Z]{2})?) \\| (.+) \\|")
    }
}

/** JSON as the catalogs of the Store have been written since the first one, so that a new one differs from the live one only in what is new. */
internal object CatalogJson {
    fun write(value: Any?): String = StringBuilder().also { put(it, value, 0) }.toString()

    private fun put(out: StringBuilder, value: Any?, depth: Int) {
        fun inside(open: Char, close: Char, all: Collection<() -> Unit>) {
            out.append(open)
            all.forEachIndexed { k, one ->
                out.append(if (k == 0) "\n" else ",\n").append(" ".repeat(depth + 1))
                one()
            }
            if (all.isNotEmpty()) out.append('\n').append(" ".repeat(depth))
            out.append(close)
        }
        when (value) {
            is Map<*, *> -> inside('{', '}', value.entries.map { (key, inner) -> { text(out, "$key"); out.append(": "); put(out, inner, depth + 1) } })
            is Collection<*> -> inside('[', ']', value.map { inner -> { put(out, inner, depth + 1) } })
            is String -> text(out, value)
            else -> out.append(value)
        }
    }

    private fun text(out: StringBuilder, s: String) {
        out.append('"')
        for (c in s) when (c) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            '\b' -> out.append("\\b")
            '\u000c' -> out.append("\\f")
            else -> if (c < ' ') out.append("\\u%04x".format(c.code)) else out.append(c)
        }
        out.append('"')
    }
}
