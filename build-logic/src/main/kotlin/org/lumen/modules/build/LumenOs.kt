// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings

/**
 * Settings plugin lumen.os: the Lumen OS that the modules are built with. The module API, the shared libraries, their texts, Core's classes for the tests and the menus of all
 * models are its files, and nothing of them has a copy here.
 *   lumenOsCommit   in gradle.properties: the commit. It is fetched from GitHub into build/lumen-os, once. Git compares each file with the name that the commit gives it.
 *                   -PlumenOsCommit=main (a commit, a branch or a tag) takes another one for this run
 *   -PlumenOs=DIR   a checkout of your own instead, with what is changed in it
 */
class LumenOsPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        fun word(name: String) = settings.providers.gradleProperty(name).orNull
        val own = word("lumenOs")
        val place = LumenOs.place(settings.rootDir, own)
        if (own == null) LumenOs.fetch(place, word("lumenOsCommit") ?: throw GradleException("gradle.properties has no lumenOsCommit"))
        if (!File(place, "apps/core/lumen-module-api").isDirectory) throw GradleException("$place is no checkout of lumen-os")
    }
}

internal object LumenOs {
    private const val URL = "https://github.com/Project-Lumen-OS/lumen-os.git"

    fun of(project: Project): File = place(project.rootDir, project.providers.gradleProperty("lumenOs").orNull)

    fun place(root: File, own: String?): File = if (own != null) root.resolve(own).canonicalFile else File(root, "build/lumen-os")

    fun fetch(place: File, asked: String) {
        // a full commit that is there already needs no network
        if (File(place, ".git/HEAD").let { it.isFile && it.readText().trim() == asked }) return
        println("fetching lumen-os at $asked")
        place.mkdirs()
        if (!File(place, ".git").exists()) git(place, "init", "-q")
        git(place, "fetch", "-q", "--depth", "1", URL, asked)
        git(place, "checkout", "-q", "--detach", "--force", "FETCH_HEAD")
    }

    private fun git(where: File, vararg words: String) {
        val process = ProcessBuilder(listOf("git", "-C", where.path) + words).redirectErrorStream(true).start()
        val text = process.inputStream.readBytes().decodeToString()
        if (process.waitFor() != 0) throw GradleException("git ${words.joinToString(" ")} failed in $where:\n${text.trim()}")
    }
}
