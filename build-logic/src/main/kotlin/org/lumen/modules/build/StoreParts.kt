// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import groovy.json.JsonSlurper
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat

@Suppress("UNCHECKED_CAST")
internal fun entries(catalog: Map<*, *>) = catalog["modules"] as List<Map<String, Any?>>
@Suppress("UNCHECKED_CAST")
internal fun builds(entry: Map<String, Any?>) = entry["builds"] as List<Map<String, Any?>>
@Suppress("UNCHECKED_CAST")
internal fun models(build: Map<String, Any?>) = build["models"] as List<String>
internal fun sha256(file: File): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file.readBytes()))

/** The finished Lumen Core of one model, a row of core.tsv: `id package code version level model signer permissions file`. storeBuild of lumen-os writes it, and the texts of the version beside it. */
internal class CoreBuild(val id: String, val pkg: String, val code: Int, val version: String, val level: Int, val model: String, val signer: String, val permissions: List<String>, val apk: File, val changes: Map<String, String>) {
    companion object {
        fun read(folder: File): List<CoreBuild> {
            val changes = (JsonSlurper().parse(File(folder, "changes.json"), "UTF-8") as Map<*, *>).entries.associate { (id, texts) -> "$id" to (texts as Map<*, *>).entries.associate { "${it.key}" to "${it.value}" } }
            return File(folder, "core.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
                val row = line.split('\t')
                require(row.size == 9) { "core.tsv: $line" }
                val texts = requireNotNull(changes[row[0]]) { "${row[0]} ${row[3]} has no text for the Store" }.also { StoreEntry.texts(row[0], "the text about ${row[3]}", it) }
                CoreBuild(row[0], row[1], row[2].toInt(), row[3], row[4].toInt(), row[5], row[6], row[7].split(' '), File(folder, row[8]), texts)
            }.also { all -> require(all.isNotEmpty() && all.distinctBy { it.model }.size == all.size) { "core.tsv has nothing, or one model twice" } }
        }
    }
}

/** What the button of lumen-os puts into the catalogs beside the new versions of modules: a new Lumen Core for some projectors, and the way back. */
internal object StoreParts {
    /** The entries [live] with these [cores], one build for each model. The version of before stays for the images that cannot take the new one, and for every other model. */
    fun core(live: List<Map<String, Any?>>, cores: List<CoreBuild>, images: List<StoreImage>, files: MutableMap<String, File>, report: StringBuilder): List<Map<String, Any?>> {
        val plan = StorePlan(images, emptyList())
        val new = cores.groupBy { it.id }
        val none = new.keys - live.map { it["id"] }.toSet()
        require(none.isEmpty()) { "the catalog has no entry ${none.joinToString(" ")}" }
        return live.map { entry ->
            val here = new[entry["id"]] ?: return@map entry
            val old = builds(entry)
            val from = here.associateWith { plan.since(it) }
            val fresh = here.map { one ->
                require(entry["package"] == one.pkg && entry["kind"] == "core") { "${one.id} is ${entry["kind"]} ${entry["package"]} in the catalog, not the Lumen Core ${one.pkg}" }
                val mine = old.filter { one.model in models(it) }
                require(mine.all { (it["version_code"] as Int) < one.code }) { "${one.id}: the catalog has version ${mine.maxOf { it["version_code"] as Int }} for ${one.model} already, and this one is ${one.code}" }
                require(mine.all { it["signer"] == one.signer }) { "${one.id}: ${one.model} has another key in the catalog" }
                val name = "apk/${one.id}/${one.id}-${one.code}-${one.model}.apk"
                files[name] = one.apk
                val os = from.getValue(one).os
                linkedMapOf<String, Any?>("version_code" to one.code, "version_name" to one.version, "url" to "${StoreDraft.SERVER}/v3/$name", "sha256" to sha256(one.apk), "size" to one.apk.length(), "signer" to one.signer,
                    "models" to listOf(one.model), "min_os" to os.version, "min_os_code" to os.code, "core_api" to one.level, "permissions" to one.permissions, "changes" to one.changes)
            }
            val chosen = here.map { it.model }.toSet()
            fun seen(build: Map<String, Any?>) = StoreBuild(build["version_code"] as Int, build["min_os_code"] as Int, 0, models(build))
            val taken = fresh.map(::seen).toMutableList()
            val kept = old.sortedByDescending { it["version_code"] as Int }.mapNotNull { build ->
                val keeps = plan.keeps(seen(build), taken).toSet()
                taken += seen(build)
                models(build).filter { it in keeps || it !in chosen }.let { if (it.isEmpty()) null else LinkedHashMap(build).apply { put("models", it) } }
            }
            val one = here.first()
            report.append("\n## ${one.id} ${one.version} (${one.code})\n\nLumen Core, level ${one.level}.\n\n| from | models |\n|---|---|\n")
            for ((os, all) in here.groupBy { from.getValue(it).os }) report.append("| ${os.version} | ${all.joinToString(" ") { it.model }} |\n")
            for (build in kept.filter { build -> models(build).any { it in chosen } }) report.append("\n${build["version_name"]} stays for ${models(build).joinToString(" ")} from ${build["min_os"]}.\n")
            report.append("\n| language | what is new |\n|---|---|\n")
            for (language in listOf("en", "ru")) report.append("| $language | ${one.changes[language]} |\n")
            entry + ("builds" to fresh + kept)
        }
    }

    /**
     * The way back. The press has brought its versions into v4 at least, so that one says for each of the [ids] to which signed set it goes back for the [chosen] models: the newest one in [folder] whose v4 does not have
     * its present version there. [of] gives the entries of both catalogs, and the answer has them as that set has them. For every other model the builds stay, and an entry that is for nobody then goes.
     */
    fun back(of: Map<String, List<Map<String, Any?>>>, ids: List<String>, chosen: Set<String>, folder: File, report: StringBuilder): Map<String, List<Map<String, Any?>>> {
        // A set has the serial of its v4 in both names.
        val sets = folder.listFiles().orEmpty().mapNotNull { Regex("v4-(\\d+)\\.json").matchEntire(it.name)?.groupValues?.get(1)?.toInt() }.sortedDescending()
        val read = HashMap<String, List<Map<String, Any?>>>()
        fun set(name: String, serial: Int) = read.getOrPut("$name-$serial") { entries(JsonSlurper().parse(File(folder, "$name-$serial.json"), "UTF-8") as Map<*, *>) }
        fun entry(all: List<Map<String, Any?>>, id: String) = all.firstOrNull { it["id"] == id }
        fun mine(entry: Map<String, Any?>?) = entry?.let(::builds).orEmpty().filter { build -> models(build).any { it in chosen } }
        fun code(entry: Map<String, Any?>?) = mine(entry).maxOfOrNull { it["version_code"] as Int }
        fun bare(build: Map<String, Any?>) = CatalogJson.write(build - "models")
        val to = ids.associateWith { id ->
            val now = requireNotNull(code(entry(of.getValue("v4"), id))) { "$id is not in the catalog for these models, so there is nothing to take back" }
            requireNotNull(sets.firstOrNull { serial -> (code(entry(set("v4", serial), id)) ?: 0) < now }) { "$id: every signed list that is there has version $now already" }.also { serial ->
                val then = mine(entry(set("v4", serial), id)).joinToString { "${it["version_name"]} for ${models(it).filter { model -> model in chosen }.joinToString(" ")} from ${it["min_os"]}" }
                report.append("\n## $id\n\nWithout $now, as in the list $serial: ${then.ifEmpty { "not there for ${chosen.joinToString(" ")}" }}.\n")
            }
        }
        return of.mapValues { (name, live) ->
            live.mapNotNull { entry ->
                val then = entry(set(name, to["${entry["id"]}"] ?: return@mapNotNull entry), "${entry["id"]}")
                // Each build has its place of then, so that a list to which nothing happens keeps its bytes.
                val old = then?.let(::builds).orEmpty().associateBy(::bare)
                val others = builds(entry).associate { build -> bare(build) to models(build).filter { it !in chosen } }
                val all = builds(entry).filter { bare(it) !in old }.map { it to others.getValue(bare(it)) } + old.map { (key, build) -> others[key].orEmpty().let { left -> build to models(build).filter { it in chosen || it in left } + (left - models(build).toSet()) } }
                all.filter { it.second.isNotEmpty() }.map { (build, models) -> LinkedHashMap(build).apply { put("models", models) } }.let { if (it.isEmpty()) null else (then ?: entry) + ("builds" to it) }
            }
        }
    }
}
