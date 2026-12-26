// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import groovy.json.JsonSlurper
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipFile
import org.gradle.api.GradleException
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** A Lumen OS as the catalog names it: `min_os` and its number. */
internal data class Os(val version: String, val code: Int)

/** One image that is out, a row of ./gradlew :release:storeImages of lumen-os: the Lumen Core that it has itself. [out] is false for the one that comes next. */
internal data class StoreImage(val model: String, val os: Os, val coreApi: Int, val recipe: String, val out: Boolean) {
    companion object {
        fun read(lines: List<String>): List<StoreImage> = lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
            val row = line.split('\t')
            require(row.size == 6) { "the table of the images: $line" }
            StoreImage(row[0], Os(row[1], row[2].toInt()), row[3].toInt(), row[4], row[5] != "next")
        }
    }
}

/** A version of a module as the catalog has or gets it, as far as it decides who sees it. */
internal data class StoreBuild(val code: Int, val minOs: Int, val minCore: Int, val models: List<String>)

/**
 * Who gets a new version of a module, and which versions before it are still needed.
 * [cores] are the versions of Lumen Core that the catalog brings: model, the oldest image, the level.
 */
internal class StorePlan(private val images: List<StoreImage>, private val cores: List<Triple<String, Int, Int>>) {
    private val byModel = images.groupBy { it.model }.mapValues { (_, all) -> all.sortedBy { it.os.code } }

    /**
     * The models that an entry names. The name of a Core recipe stands for those of its models that the catalog brings a Core to: a projector is opened for the Store with that row,
     * and has every module for its recipe from then on. A model that is named itself always counts.
     */
    fun models(named: List<String>): List<String> {
        val recipes = images.map { it.recipe }.toSet()
        return named.flatMap { word ->
            if (word !in recipes || word in byModel) listOf(word)
            else images.filter { it.recipe == word && cores.any { (model) -> model == it.model } }.map { it.model }.distinct().sorted()
        }.distinct()
    }

    /** The oldest image of [model] on which a module that needs [minCore] works: by the Core that it has, or by one that the Store brings there. */
    fun first(model: String, minCore: Int): StoreImage? = byModel[model].orEmpty().firstOrNull { image ->
        image.coreApi >= minCore || cores.any { (of, from, level) -> of == model && from <= image.os.code && level >= minCore }
    }

    /**
     * The models that keep the version [old] beside the [newer] ones: those with an image that is out whose own Core has what it needs, and none of the newer ones. Nobody
     * has to take a new Core first for what he can have now.
     */
    fun keeps(old: StoreBuild, newer: List<StoreBuild>): List<String> = old.models.filter { model ->
        val all = byModel[model] ?: return@filter true                          // no table of its images: it stays as it is
        all.any { image -> image.out && fits(old, image) && newer.none { it.code > old.code && model in it.models && fits(it, image) } }
    }

    private fun fits(build: StoreBuild, image: StoreImage) = image.os.code >= build.minOs && image.coreApi >= build.minCore
}

/**
 * `storeDraft`: the next catalogs of Lumen Store, out of the live ones, the modules of this tree and the table of the images that are out. Nothing is signed and nothing is sent.
 *   -Pimages=FILE     the table, by ./gradlew :release:storeImages -Pto=FILE of lumen-os
 *   -Plive=DIR        v3.json and v4.json, the live catalogs. Without it they are read from the server of the Store
 *   -Pmodules=a,b     only these. Without it every module whose version is higher than the one of the catalog, or that is new there
 *   -Ppackages=DIR    the signed packages, <id>/<id>-<versionCode>.apk. Without it the packages of this build stand in for them, and the result is a draft
 *   -Pserial=V4,V3    the serials, else one more than the live ones
 * build/store then has v3/catalog.json and v4/catalog.json, the packages and pictures that are new, CHANGES.md with the difference, OFFERS.tsv: what the Store shows on each image, and
 * published.tsv, which goes into lumen-os when they are out ([Published]).
 */
@DisableCachingByDefault(because = "it asks a server and another repository")
abstract class StoreDraft : LumenOsTask() {
    @get:Internal abstract val modules: ListProperty<String>
    @get:Internal abstract val images: Property<String>
    @get:Internal abstract val live: Property<String>
    @get:Internal abstract val only: Property<String>
    @get:Internal abstract val packages: Property<String>
    @get:Internal abstract val serial: Property<String>
    @get:Internal abstract val apksigner: Property<File>

    /** One module of this tree and what the catalog gets of it. */
    private inner class New(val id: String) {
        val folder = File(root.get(), "apps/modules/$id")
        val entry = requireNotNull(StoreEntry.of(folder)) { "$id has no ${StoreEntry.FILE}, so it is not for the Store" }
        private val manifest = File(folder, "AndroidManifest.xml").readText()
        private fun said(name: String) = requireNotNull(Regex("$name=\"([^\"]+)\"").find(manifest)) { "$id: the manifest has no $name" }.groupValues[1]
        val pkg = said("package")
        val code = said("android:versionCode").toInt()
        val version = said("android:versionName")
        val core = CoreLevelTask.read(root.get(), id)
        val changes by lazy { requireNotNull(StoreEntry.changes(folder, version)) { "$id: CHANGELOG.md has no \"## What the Store says about $version\"" } }
        private val unsigned = File(root.get(), "build/apks/$id.apk")
        val signed = packages.orNull != null
        val apk: File = if (signed) root.get().resolve(packages.get()).resolve("$id/$id-$code.apk").also { same(it) } else unsigned
        val art: File? = File(folder, "store/art.png").takeIf { it.isFile }
        val rows: String = ZipFile(apk).use { zip -> zip.getInputStream(zip.getEntry("assets/lumen_module/rows.tsv")).readBytes().decodeToString() }

        /** The signed package is the one of this tree, and signed with the key of the modules. */
        private fun same(signed: File) {
            require(signed.isFile) { "no signed package $signed" }
            fun inside(apk: File) = ZipFile(apk).use { zip -> zip.entries().asSequence().filter { !it.name.startsWith("META-INF/") }.associate { it.name to it.crc } }
            require(inside(signed) == inside(unsigned)) { "$signed is not the package that this tree gives" }
            val process = ProcessBuilder(apksigner.get().path, "verify", "--print-certs", signed.path).redirectErrorStream(true).start()
            val text = process.inputStream.readBytes().decodeToString()
            require(process.waitFor() == 0 && "certificate SHA-256 digest: $SIGNER" in text) { "$signed is not signed with the key of the modules:\n$text" }
        }
    }

    @TaskAction
    fun draft() {
        val out = File(root.get(), "build/store").apply { deleteRecursively(); mkdirs() }
        val table = StoreImage.read(root.get().resolve(images.orNull ?: throw GradleException("-Pimages=FILE: ./gradlew :release:storeImages -Pto=FILE of lumen-os writes it")).readLines())
        val now = listOf("v4", "v3").associateWith { JsonSlurper().parseText(liveText(it)) as Map<*, *> }
        val serials = serial.orNull?.split(',')?.map { it.trim().toInt() } ?: now.values.map { (it["serial"] as Int) + 1 }
        require(serials.size == 2 && serials[0] > serials[1]) { "the serial of v4 is above the one of v3, not $serials" }
        val old = codes(now.getValue("v4"))
        val asked = only.orNull?.split(',')?.map { it.trim() }
        val new = (asked ?: modules.get().filter { StoreEntry.of(File(root.get(), "apps/modules/$it")) != null }).map(::New)
            .filter { module -> (module.code > (old[module.id] ?: 0)).also { if (!it && asked != null) throw GradleException("${module.id}: the catalog has version ${old[module.id]} already, and the manifest says ${module.code}") } }
        if (new.isEmpty()) { logger.lifecycle("Every module is in the catalog as it is here."); return }
        val files = LinkedHashMap<String, File>()
        val report = StringBuilder()
        now.entries.forEachIndexed { k, (name, catalog) ->
            val changed = catalog(catalog, serials[k], new, table, files, if (name == "v4") report else null)
            File(out, "$name/catalog.json").apply { parentFile.mkdirs() }.writeText(CatalogJson.write(changed))
        }
        for ((name, from) in files) from.copyTo(File(out, name))
        val head = if (packages.orNull != null) "The packages are signed. The two catalogs still need their signatures.\n"
            else "DRAFT. The packages are not signed: their sha256 and size change with the signature. Run it again with -Ppackages=<the signed ones>.\n"
        File(out, "CHANGES.md").writeText("# The next catalogs of Lumen Store\n\n$head\nv4: serial ${now.getValue("v4")["serial"]} to ${serials[0]}. v3: serial ${now.getValue("v3")["serial"]} to ${serials[1]}.\n$report")
        val api = lumenOs.get()
        val said = new.map { Published.row(it.id, it.version, File(root.get(), "build/modules/${it.id}/apk/classes.jar"), File(api, CoreLevelTask.LEVELS).readLines(), File(api, Published.PROTOCOL).readText()) }
        File(out, "published.tsv").writeText(Published.with(File(api, Published.FILE).takeIf { it.isFile }?.readLines().orEmpty(), said).joinToString("") { "$it\n" })
        // the Store's own classes read it, and say what each projector sees
        val images = File(temporaryDir, "images.tsv").apply { writeText(table.joinToString("") { "${it.model}\t${it.os.version}\t${it.os.code}\t${it.coreApi}\n" }) }
        ask(listOf("Offers"), listOf(File(lumenOs.get(), "apps/store/src/org/lumen/store/Catalog.java")), "org.lumen.store.Offers", SIGNER, images.path, File(out, "OFFERS.tsv").path,
            File(out, "v4/catalog.json").path, File(out, "v3/catalog.json").path)
        logger.lifecycle("$out: ${new.joinToString { "${it.id} ${it.version}" }}. Nothing is signed, nothing is sent.")
    }

    private fun liveText(name: String): String = live.orNull?.let { root.get().resolve(it).resolve("$name.json").readText() }
        ?: URI("$SERVER/$name/catalog.json").toURL().openConnection().apply { connectTimeout = 20_000; readTimeout = 60_000 }.getInputStream().use { it.readBytes().decodeToString() }

    @Suppress("UNCHECKED_CAST")
    private fun entries(catalog: Map<*, *>) = catalog["modules"] as List<Map<String, Any?>>

    @Suppress("UNCHECKED_CAST")
    private fun builds(entry: Map<String, Any?>) = entry["builds"] as List<Map<String, Any?>>

    @Suppress("UNCHECKED_CAST")
    private fun models(build: Map<String, Any?>) = build["models"] as List<String>

    private fun codes(catalog: Map<*, *>): Map<String, Int> = entries(catalog).associate { entry -> "${entry["id"]}" to (builds(entry).maxOfOrNull { it["version_code"] as Int } ?: 0) }

    private fun catalog(live: Map<*, *>, serial: Int, new: List<New>, table: List<StoreImage>, files: MutableMap<String, File>, report: StringBuilder?): Map<String, Any?> {
        val cores = entries(live).filter { it["kind"] == "core" }.flatMap(::builds).flatMap { build -> models(build).map { Triple(it, build["min_os_code"] as Int, build["core_api"] as Int) } }
        val plan = StorePlan(table, cores)
        val all = entries(live).toMutableList()
        for (module in new) {
            val at = all.indexOfFirst { it["id"] == module.id }
            val entry = entry(module, all.getOrNull(at), plan, files, report)
            // a new module stands behind the last one, before the apps
            if (at >= 0) all[at] = entry else all.add(all.indexOfLast { it["kind"] == "module" } + 1, entry)
        }
        return live.entries.associate { (key, value) -> "$key" to if (key == "serial") serial else if (key == "modules") all else value }
    }

    private fun entry(module: New, before: Map<String, Any?>?, plan: StorePlan, files: MutableMap<String, File>, report: StringBuilder?): Map<String, Any?> {
        val id = module.id
        val said = module.entry
        val need = module.core.level
        val named = plan.models(said.models)
        val first = named.associateWith { requireNotNull(plan.first(it, need)) { "$id needs Core $need, and no image of $it has it or can get it" } }
        val groups = named.groupBy { first.getValue(it).os }.toList().sortedBy { (_, models) -> named.indexOf(models.first()) }
        val name = "$id/$id-${module.code}.apk"
        files["apk/$name"] = module.apk
        val art = module.art?.let { picture ->
            val sum = sha256(picture)
            val same = before?.let(::builds).orEmpty().firstNotNullOfOrNull { build -> (build["art"] as? Map<*, *>)?.takeIf { it["sha256"] == sum } }
            same ?: linkedMapOf("url" to "$SERVER/v3/art/$id-${module.code}.png", "sha256" to sum, "size" to picture.length()).also { files["art/$id-${module.code}.png"] = picture }
        }
        val fresh = groups.map { (os, models) ->
            linkedMapOf<String, Any?>("version_code" to module.code, "version_name" to module.version, "url" to "$SERVER/v3/apk/$name", "sha256" to sha256(module.apk), "size" to module.apk.length(), "signer" to SIGNER,
                "models" to models, "min_os" to os.version, "min_os_code" to os.code, "min_core" to need, "rows" to module.rows).apply {
                if (art != null) put("art", art)
                put("changes", module.changes)
            }
        }
        // from the newest one down: each version before this one stays for whom it still is the best
        val taken = fresh.map(::seen).toMutableList()
        val kept = before?.let(::builds).orEmpty().sortedByDescending { it["version_code"] as Int }.mapNotNull { build ->
            val models = plan.keeps(seen(build), taken)
            taken += seen(build)
            if (models.isEmpty()) null else LinkedHashMap(build).apply { put("models", models) }
        }
        if (report != null) tell(report, module, before, groups, first, kept)
        val head = linkedMapOf<String, Any?>("id" to id, "package" to module.pkg, "kind" to "module", "level" to said.level, "preinstalled" to false, "developer" to said.developer, "category" to said.category,
            "icon" to said.icon, "summary" to said.summary, "name" to said.name)
        if (before != null) require(before["package"] == module.pkg) { "$id is ${before["package"]} in the catalog" }
        return head + ("builds" to fresh + kept)
    }

    private fun seen(build: Map<String, Any?>) = StoreBuild(build["version_code"] as Int, build["min_os_code"] as Int, build["min_core"] as? Int ?: 1, models(build))

    private fun tell(report: StringBuilder, module: New, before: Map<String, Any?>?, groups: List<Pair<Os, List<String>>>, first: Map<String, StoreImage>, kept: List<Map<String, Any?>>) {
        val old = before?.let(::builds).orEmpty()
        report.append("\n## ${module.id} ${module.version} (${module.code})\n\n")
        report.append(if (before == null) "New in the Store.\n" else "Now: ${old.map { "${it["version_name"]} (${it["version_code"]})" }.distinct().joinToString()}.\n")
        report.append("It needs Lumen Core ${module.core.level}: ${module.core.why}.\n\n| from | models |\n|---|---|\n")
        for ((os, models) in groups) report.append("| ${os.version}${if (first.getValue(models.first()).out) "" else ", which is not out yet"} | ${models.joinToString(" ")} |\n")
        for ((version, builds) in kept.groupBy { it["version_name"] }) report.append("\n$version stays for the images whose own Core is older: ${builds.joinToString { "${models(it).joinToString(" ")} from ${it["min_os"]}" }}.\n")
        val gone = old.flatMap(::models).toSet() - groups.flatMap { it.second }.toSet()
        val come = groups.flatMap { it.second }.toSet() - old.flatMap(::models).toSet()
        if (before != null && come.isNotEmpty()) report.append("\nNew models: ${come.sorted().joinToString(" ")}.\n")
        if (gone.isNotEmpty()) report.append("\nThese models get no new version: ${gone.sorted().joinToString(" ")}.\n")
        if (before != null) for (key in listOf("name", "summary", "category", "icon", "level", "developer")) {
            val here: Any = when (key) { "name" -> module.entry.name; "summary" -> module.entry.summary; "category" -> module.entry.category; "icon" -> module.entry.icon; "level" -> module.entry.level; else -> module.entry.developer }
            if (before[key] != here) report.append("\nThe $key is another one.\n")
        }
        report.append("\n| language | what is new |\n|---|---|\n")
        for (language in listOf("en", "ru")) report.append("| $language | ${module.changes[language]} |\n")
    }

    private fun sha256(file: File): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file.readBytes()))

    companion object {
        const val SERVER = "https://api.lumen-os.net/store"
        /** The certificate of the Lumen module key (keys/public/lumen-module.x509.pem of lumen-os). Core and the Store believe a module only with it. */
        const val SIGNER = "69314f6e631a3746f160b9c38f9dd975e640e0396571b0e9616f78ef2370cecc"
    }
}
