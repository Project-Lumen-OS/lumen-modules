// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipFile
import javax.tools.ToolProvider
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Plugin lumen.sdk: the copy of the SDK. The module API, the shared libraries, Core's classes for the tests and the documents of
 * Lumen Core belong to Lumen OS. MIRROR.tsv names the commit and the paths that this repository has a copy of.
 *   syncSdk         writes the copy anew: from that commit, from -PlumenOsCommit=<commit, branch or tag>, or from -PlumenOs=<checkout>
 *                   as its last commit has it. The commit goes into MIRROR.tsv
 *   checkSdk        red when a file of the copy is not the one of that commit, is missing or is one too many
 *   checkLumenOs    the menus of every model and the Store's own rules of that Lumen OS, asked about these modules (checks/PlacesTest.java, checks/StoreArtTest.java)
 * Without -PlumenOs the commit is fetched from GitHub into build/lumen-os.
 */
class SdkPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        fun word(name: String) = project.providers.gradleProperty(name)
        project.tasks.withType(SdkTask::class.java).configureEach {
            root.set(project.rootDir)
            checkout.set(word("lumenOs"))
            commit.set(word("lumenOsCommit"))
        }
        project.tasks.register("syncSdk", SyncSdk::class.java) {
            group = "lumen"
            description = "write the copy of the SDK anew: -PlumenOsCommit=main, or -PlumenOs=<checkout of lumen-os>"
        }
        project.tasks.register("checkSdk", CheckSdk::class.java) {
            group = "verification"
            description = "every file of the SDK is the one of the commit in MIRROR.tsv"
        }
        project.tasks.register("checkLumenOs", CheckLumenOs::class.java) {
            group = "verification"
            description = "the rows of every module find their place in the menu of every model (-Pupdate renews checks/places.txt)"
            update.set(word("update").map { true }.orElse(false))
        }
    }
}

/** MIRROR.tsv: the row `commit`, then a path with its filter in each row. */
internal class Mirror(private val file: File) {
    private val rows = file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
    val commit: String = rows.singleOrNull { it[0] == "commit" }?.getOrNull(1)?.takeIf(COMMIT::matches)
        ?: throw GradleException("MIRROR.tsv needs one row `commit` with a full commit of lumen-os")
    val paths: Map<String, List<String>> = rows.filter { it[0] != "commit" }.associate { it[0] to it.getOrElse(1) { "" }.split(',').filter(String::isNotEmpty) }

    fun rename(to: String) = file.writeText(file.readText().replace("commit\t$commit", "commit\t$to"))

    /** Whether [name], a file below a path, is in the copy: no pattern with `!` fits and, if there are others, one of them does. */
    fun takes(filter: List<String>, name: String): Boolean {
        val (out, only) = filter.partition { it.startsWith("!") }
        return out.none { fits(it.drop(1), name) } && (only.isEmpty() || only.any { fits(it, name) })
    }

    /** `DIR/` is a folder, `*` stands for all but a slash, `**` for everything. */
    private fun fits(pattern: String, name: String) =
        if (pattern.endsWith("/")) name.startsWith(pattern)
        else Regex(pattern.split("**").joinToString(".*") { part -> part.split("*").joinToString("[^/]*") { Regex.escape(it) } }).matches(name)

    companion object { val COMMIT = Regex("[0-9a-f]{40}") }
}

/** One file of a commit: its mode and the name that Git gives to its content. */
internal class Blob(val mode: String, val name: String)

@DisableCachingByDefault(because = "it reads another repository")
abstract class SdkTask : DefaultTask() {
    @get:Internal abstract val root: Property<File>
    @get:Internal abstract val checkout: Property<String>
    @get:Internal abstract val commit: Property<String>

    init { outputs.upToDateWhen { false } }

    internal fun mirror() = Mirror(File(root.get(), "MIRROR.tsv"))
    internal fun given(): File? = checkout.orNull?.let { root.get().resolve(it).canonicalFile }

    internal fun git(where: File, vararg words: String): String {
        val process = ProcessBuilder(listOf("git", "-C", where.path) + words).redirectErrorStream(true).start()
        val text = process.inputStream.readBytes().decodeToString()
        if (process.waitFor() != 0) throw GradleException("git ${words.joinToString(" ")} failed in $where:\n${text.trim()}")
        return text
    }

    private fun has(where: File, commit: String) = ProcessBuilder("git", "-C", where.path, "cat-file", "-e", "$commit^{commit}")
        .redirectErrorStream(true).start().run { inputStream.readBytes(); waitFor() == 0 }

    /** A repository that has [asked]: the checkout that was named, or build/lumen-os, where a commit is fetched once. */
    internal fun lumenOs(asked: String): File {
        given()?.let { own ->
            if (!has(own, asked)) throw GradleException("$own has no commit $asked, which MIRROR.tsv names. Fetch it there, or run without -PlumenOs")
            return own
        }
        val place = File(root.get(), "build/lumen-os").apply { mkdirs() }
        if (!File(place, ".git").exists()) git(place, "init", "-q")
        if (!has(place, asked)) {
            logger.lifecycle("fetching lumen-os at $asked")
            git(place, "fetch", "-q", "--depth", "1", URL, asked)
        }
        // checkLumenOs builds in it, so its files are there too
        git(place, "checkout", "-q", "--detach", "--force", asked)
        return place
    }

    /** The files of the copy as [commit] has them. */
    internal fun blobs(where: File, commit: String, mirror: Mirror): Map<String, Blob> = mirror.paths.flatMap { (path, filter) ->
        val rows = git(where, "ls-tree", "-r", "-z", "--full-tree", commit, "--", path).split('\u0000').filter(String::isNotEmpty)
        if (rows.isEmpty()) throw GradleException("lumen-os at $commit has no $path, which MIRROR.tsv names")
        rows.mapNotNull { row ->
            val (kind, name) = row.split('\t', limit = 2)
            val below = if (name == path) "" else name.removePrefix("$path/")
            if (below.isEmpty() || mirror.takes(filter, below)) name to Blob(kind.substringBefore(' '), kind.substringAfterLast(' ')) else null
        }
    }.toMap()

    /** The files that are here below the paths of MIRROR.tsv. */
    internal fun here(mirror: Mirror): Set<String> = mirror.paths.keys.flatMap { path ->
        File(root.get(), path).walkTopDown().filter { it.isFile }.map { it.relativeTo(root.get()).invariantSeparatorsPath }
    }.toSet()

    /** Compiles our [checks] (checks/NAME.java) with [sources] of the Lumen OS in [place], and runs [main] with [words]. */
    internal fun ask(place: File, checks: List<String>, sources: List<File>, main: String, vararg words: String) {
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

    companion object { const val URL = "https://github.com/Project-Lumen-OS/lumen-os.git" }
}

@DisableCachingByDefault(because = "it writes sources")
abstract class SyncSdk : SdkTask() {
    @TaskAction
    fun sync() {
        val mirror = mirror()
        val own = given()
        val asked = commit.orNull
        val to = when {
            own != null -> git(own, "rev-parse", "--verify", "${asked ?: "HEAD"}^{commit}").trim()
            asked == null -> mirror.commit
            Mirror.COMMIT.matches(asked) -> asked
            else -> git(root.get(), "ls-remote", URL, "refs/heads/$asked", "refs/tags/$asked").substringBefore('\t').trim()
                .takeIf(Mirror.COMMIT::matches) ?: throw GradleException("lumen-os has no branch and no tag $asked")
        }
        val from = lumenOs(to)
        val files = blobs(from, to, mirror)
        val archive = File(temporaryDir, "sdk.zip")
        git(from, "archive", "--format=zip", "-o", archive.path, to, "--", *mirror.paths.keys.toTypedArray())
        for (path in mirror.paths.keys) File(root.get(), path).deleteRecursively()
        ZipFile(archive).use { zip ->
            for ((name, blob) in files) {
                val file = File(root.get(), name).apply { parentFile.mkdirs() }
                zip.getInputStream(zip.getEntry(name)).use { input -> file.outputStream().use(input::transferTo) }
                if (blob.mode == "100755") Files.setPosixFilePermissions(file.toPath(), Files.getPosixFilePermissions(file.toPath()) + EXECUTE)
            }
        }
        archive.delete()
        mirror.rename(to)
        logger.lifecycle("syncSdk: ${files.size} files of lumen-os at $to")
    }

    private companion object {
        val EXECUTE = setOf(PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.GROUP_EXECUTE, PosixFilePermission.OTHERS_EXECUTE)
    }
}

@DisableCachingByDefault(because = "it asks another repository")
abstract class CheckSdk : SdkTask() {
    @TaskAction
    fun check() {
        val mirror = mirror()
        val files = blobs(lumenOs(mirror.commit), mirror.commit, mirror)
        val here = here(mirror)
        val faults = (files.keys - here).map { "$it is missing" } + (here - files.keys).map { "$it is not in lumen-os" } +
            (here intersect files.keys).filter { git(File(root.get(), it).readBytes()) != files.getValue(it).name }.map { "$it is changed" }
        if (faults.isNotEmpty()) throw GradleException("The copy of the SDK is not lumen-os at ${mirror.commit}:\n  ${faults.sorted().take(40).joinToString("\n  ")}\n" +
            "These files change in lumen-os first. ./gradlew syncSdk writes them as they are there (CONTRIBUTING.md).")
        logger.lifecycle("checkSdk: ${files.size} files, all as in lumen-os at ${mirror.commit}")
    }

    /** The name that Git gives to this content. */
    private fun git(bytes: ByteArray): String = MessageDigest.getInstance("SHA-1").run {
        update("blob ${bytes.size}\u0000".encodeToByteArray())
        HexFormat.of().formatHex(digest(bytes))
    }
}

@DisableCachingByDefault(because = "it runs the tests of another repository")
abstract class CheckLumenOs : SdkTask() {
    @get:Internal abstract val update: Property<Boolean>

    @TaskAction
    fun check() {
        val place = lumenOs(commit.orNull?.takeIf(Mirror.COMMIT::matches) ?: mirror().commit)
        logger.lifecycle("with $place at ${git(place, "rev-parse", "HEAD").trim()}")
        run("appReports of lumen-os", place, "./gradlew", "--no-daemon", "--console=plain", "--quiet", "appReports")
        val menu = "apps/core/lumen-menu/src/org/lumen/menu"
        val modules = File(root.get(), "apps/modules").path
        ask(place, listOf("PlacesTest"), listOf(menu, "$menu/utils").flatMap { File(place, it).listFiles { file -> file.extension == "java" }.orEmpty().toList() }, "org.lumen.menu.PlacesTest",
            File(place, "build/gradle/app-reports/models").path, modules, File(root.get(), "checks/places.txt").path, *(if (update.get()) arrayOf("--update") else emptyArray()))
        ask(place, listOf("StoreArtTest"), listOf(File(place, "apps/store/src/org/lumen/store/Catalog.java")), "org.lumen.store.StoreArtTest", modules)
    }
}
