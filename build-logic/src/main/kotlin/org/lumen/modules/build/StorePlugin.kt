// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Plugin lumen.store, for the root project: the way of a module from an empty folder into the catalog of Lumen Store (docs/NEW_MODULE.md, docs/architecture/LUMEN_STORE.md).
 *   newModule     a new module out of template/module
 *   checkStore    what each module says of itself for the Store, and the level of Lumen Core that it needs, which README.md repeats (-Pupdate writes it there)
 *   checkLumenOs  whether the menus of all models and the Store take these modules (checks/test/lumen-os)
 *   storeDraft    the next catalogs, not signed ([StoreDraft])
 */
class StorePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        fun word(name: String) = project.providers.gradleProperty(name)
        val modules = File(project.rootDir, "apps/modules").listFiles().orEmpty().filter { File(it, "app.layers").isFile }.map { it.name }.sorted()
        project.tasks.register("newModule", NewModule::class.java) {
            group = "lumen"
            description = "make a new module out of template/module: -Pid=scene-light \"-Pname=Scene light\""
            root.set(project.rootDir)
            id.set(word("id"))
            title.set(word("name"))
        }
        project.tasks.register("checkStore", CheckStore::class.java) {
            group = "verification"
            description = "what every module says of itself for the Store, and the level of Lumen Core that it needs (-Pupdate writes the levels into README.md)"
            dependsOn(modules.map { ":$it:coreLevel" } + ":template:coreLevel")
            root.set(project.rootDir)
            lumenOs.set(LumenOs.of(project))
            this.modules.set(modules)
            update.set(updates(project))
        }
        project.tasks.register("lumenOsMenus", LumenOsMenus::class.java) {
            description = "the finished menus of all models, by the build of Lumen OS"
            root.set(project.rootDir)
            lumenOs.set(LumenOs.of(project))
        }
        project.tasks.register("checkLumenOs") {
            group = "verification"
            description = "the rows of every module find their place in the menu of every model of Lumen OS, and its Store takes the pictures (-Pupdate renews checks/places.txt)"
            dependsOn(":checks:lumenOsTest")
        }
        project.tasks.register("storeDraft", StoreDraft::class.java) {
            group = "lumen"
            description = "the next catalogs of the Store in build/store, not signed: -Pimages=FILE [-Plive=DIR] [-Pmodules=a,b] [-Ppackages=DIR] [-Pserial=V4,V3] [-Pmodels=a,b] [-Pcore=DIR | -Pback=a,b -Pbefore=DIR]"
            // The way back takes what was signed before, so nothing is built for it.
            val asked = word("modules").orNull?.split(',')?.map { it.trim() }?.filter { it in modules }
            if (!word("back").isPresent) dependsOn((asked ?: modules).map { ":$it:coreLevel" })
            this.modules.set(modules)
            root.set(project.rootDir)
            lumenOs.set(LumenOs.of(project))
            val store = project.provider { Recipe(project.rootDir, LumenOs.of(project), File(LumenOs.of(project), "apps/store/app.layers")).libraries() }
            libraries.from(store.map { names -> project.configurations.detachedConfiguration(*names.map { project.dependencies.create(project.library(it)) }.toTypedArray()) })
            for ((property, name) in listOf(images to "images", live to "live", only to "modules", packages to "packages", serial to "serial", chosen to "models", core to "core", back to "back", before to "before")) property.set(word(name))
            val sdk = word("lumen.sdk").orElse(project.providers.environmentVariable("ANDROID_HOME")).orElse(project.providers.environmentVariable("ANDROID_SDK_ROOT")).orElse("")
            apksigner.set(sdk.map { File(it, "build-tools/36.0.0/apksigner") })
        }
    }

    companion object {
        /** Whether README.md and checks/places.txt are written instead of compared: with -Pupdate, and by `ready`, which leaves nothing to do by hand. */
        fun updates(project: Project): Provider<Boolean> {
            val ready = project.gradle.startParameter.taskNames.any { it.substringAfterLast(':') == ModulePlugin.READY }
            return project.providers.gradleProperty("update").map { true }.orElse(ready)
        }
    }
}

/** The task `checkStore`. */
@DisableCachingByDefault(because = "it takes less time than a look into the cache")
abstract class CheckStore : DefaultTask() {
    @get:Internal abstract val root: Property<File>
    @get:Internal abstract val lumenOs: Property<File>
    @get:Internal abstract val modules: ListProperty<String>
    @get:Internal abstract val update: Property<Boolean>

    @TaskAction
    fun check() {
        val faults = ArrayList<String>()
        fun ask(what: () -> Unit) { try { what() } catch (e: IllegalArgumentException) { faults += "${e.message}" } }
        val icons = File(lumenOs.get(), "apps/core/lumen-icons/res/drawable")
        for (folder in modules.get().map { File(root.get(), "apps/modules/$it") } + File(root.get(), "template/module")) ask {
            val entry = StoreEntry.of(folder) ?: return@ask
            require(File(icons, "lumen_ic_${entry.icon}.xml").isFile) { "${folder.name}/${StoreEntry.FILE}: apps/core/lumen-icons has no sign ${entry.icon}" }
            val version = ModuleManifest(folder).version
            require(StoreEntry.changes(folder, version) != null) { "${folder.name}/CHANGELOG.md has no \"## What the Store says about $version\"" }
        }
        ask { readme() }
        if (faults.isNotEmpty()) throw GradleException(faults.joinToString("\n"))
    }

    /** The table of the modules in README.md: a row for each, and in its last column the level that the build has worked out. */
    private fun readme() {
        val file = File(root.get(), "README.md")
        val levels = modules.get().associateWith { CoreLevelTask.read(root.get(), it) }
        val lines = file.readLines()
        val rows = lines.withIndex().mapNotNull { (n, line) -> ROW.matchEntire(line)?.let { n to it.groupValues } }
        val said = rows.associate { (_, row) -> row[1] to row }
        val wrong = levels.filter { (id, level) -> said[id]?.get(3) != "${level.level}" }
        val gone = said.keys - levels.keys
        if (wrong.isEmpty() && gone.isEmpty()) return
        require(update.get()) {
            "README.md, the table of the modules: " + (wrong.map { (id, level) -> "$id needs Core ${level.level} (${level.why})" + (said[id]?.let { ", not ${it[3]}" } ?: " and has no row") } +
                gone.map { "there is no module $it" }).joinToString("; ") + ". ./gradlew checkStore -Pupdate writes it"
        }
        val table = levels.toSortedMap().map { (id, level) -> "| [`$id`](apps/modules/$id) | ${said[id]?.get(2) ?: about(id)} | ${level.level} |" }
        val (from, to) = rows.first().first to rows.last().first
        file.writeText((lines.take(from) + table + lines.drop(to + 1)).joinToString("\n", postfix = "\n"))
        logger.lifecycle("README.md: wrote the table of the modules")
    }

    private fun about(id: String): String = StoreEntry.of(File(root.get(), "apps/modules/$id"))?.let { "${it.name["en"]}: ${it.summary["en"]}" } ?: id

    private companion object { val ROW = Regex("\\| \\[`([a-z0-9-]+)`]\\([^)]*\\) \\| (.*) \\| (\\d+) \\|") }
}
