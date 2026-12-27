// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.util.Properties

/**
 * The source tree of one module APK from its recipe (the module folder's app.layers). What a recipe may say:
 *
 *   app NAME              the APK name (LumenModuleClipGuard)
 *   module NAME           a shared source module of Lumen OS: apps/core/NAME, else vendors/<vendor>/modules/NAME;
 *                         its module.conf names it (name=, package=, depends=). Its
 *                         module.conf, README*.md, CONTRACT.md, *.tsv outside assets/, test/, tools/, image/ and share/
 *                         never enter the APK
 *   take NAME PATTERN...  only these files of a shared module, each at the place that it has there
 *                         (take lumen-menu res/values<any>/lumen_strings_3d.xml: a text in every language)
 *   library NAME          a library of others, by its name in gradle/libs.versions.toml: the package gets all of its classes. A shared
 *                         module that needs one says so itself (libraries= in its module.conf)
 *   file SRC DEST         one file (SRC) at DEST in the APK tree
 *   top DIR               the module folder itself (its files win over nothing: a top file may not shadow a base file)
 *   skip PATTERN          never in the tree: DIR/ (a folder at the top of a layer), a pattern with '/' (on the path) or a
 *                         file name pattern (at any depth)
 *
 * Paths are relative to the root of this repository, and a SRC that it does not have to the root of Lumen OS. Errors are collected and thrown together.
 */
class Recipe(private val root: File, private val os: File, private val file: File) {
    /** One line: its word, what stands behind it, and its place, for the faults. */
    private class Line(val word: String, val args: List<String>, val where: String)

    private val lines = file.readLines().withIndex().filter { (_, text) -> text.substringBefore('#').isNotBlank() }.map { (n, text) ->
        val words = text.substringBefore('#').trim().split(Regex("\\s+"))
        val where = "${file.relativeTo(root).path}:${n + 1}"
        val least = requireNotNull(WORDS[words[0]]) { "$where: '${words[0]}' is not a module recipe word here (${WORDS.keys.joinToString()})" }
        require(words.size > least) { "$where: '${words[0]}' needs more words" }
        Line(words[0], words.drop(1), where)
    }
    val app: String = requireNotNull(all("app").lastOrNull()) { "${file.path}: no 'app NAME' line" }.args[0]

    private fun all(word: String) = lines.filter { it.word == word }

    /** The libraries of others that the package gets, those of its shared modules too. */
    fun libraries(): List<String> = (all("library").map { it.args[0] } + all("module").flatMap { words(conf(folder(it.args[0])), "libraries") }).distinct()

    /** The libraries that the sources of [folders], shared modules of Lumen OS, may call. Only this word of their module.conf counts here. */
    private fun needed(folders: List<File>) = folders.map { File(it, "module.conf") }.filter { it.isFile }.flatMap { file -> words(Properties().apply { file.reader().use { load(it) } }, "libraries") }

    /** {path in the APK tree: source file}. */
    fun assemble(): Map<String, File> {
        val errors = ArrayList<String>()
        val files = LinkedHashMap<String, File>()
        val givenBy = HashMap<String, String>()
        fun put(path: String, from: File, by: String, where: String) {
            givenBy.put(path, by)?.let { errors += "$where: $path comes from $it and from $by" }
            files[path] = from
        }
        val skips = all("skip").flatMap { it.args }
        val named = (all("module") + all("take")).map { it.args[0] }.toSet()
        for (line in lines) try {
            when (line.word) {
                "module" -> {
                    val folder = folder(line.args[0])
                    for (other in words(conf(folder), "depends")) if (other !in named) errors += "${line.where}: ${folder.name} depends on $other, which this recipe does not name"
                    for ((path, from) in walk(folder, skips + NEVER)) if (path.startsWith("assets/") || !path.endsWith(".tsv")) put(path, from, folder.name, line.where)
                }
                "take" -> {
                    val folder = folder(line.args[0])
                    val there = walk(folder, emptyList())
                    for (pattern in line.args.drop(1)) {
                        val hit = there.filterKeys { matches(pattern, it) }
                        if (hit.isEmpty()) errors += "${line.where}: ${folder.name} has no $pattern"
                        for ((path, from) in hit) put(path, from, folder.name, line.where)
                    }
                }
                "file" -> {
                    val (from, to) = line.args
                    put(to, listOf(File(root, from), File(os, from)).firstOrNull { it.isFile } ?: throw IllegalArgumentException("no file $from"), from, line.where)
                }
                "top" -> {
                    val folder = File(root, line.args[0])
                    require(folder.isDirectory) { "no folder ${line.args[0]}" }
                    for ((path, from) in walk(folder, skips)) put(path, from, line.args[0], line.where)
                }
            }
        } catch (e: IllegalArgumentException) { errors += "${line.where}: ${e.message}" }
        require(errors.isEmpty()) { errors.joinToString("\n") }
        return files
    }

    /** Where a shared module of Lumen OS lies. */
    private fun folder(name: String): File = (listOf(File(os, "apps/core/$name")) + File(os, "vendors").listFiles().orEmpty().sorted().map { File(it, "modules/$name") })
        .firstOrNull { it.isDirectory } ?: throw IllegalArgumentException("Lumen OS has no shared module $name")

    /** What a shared module says of itself. */
    private fun conf(folder: File): Properties {
        val file = File(folder, "module.conf")
        require(file.isFile) { "${folder.name} has no module.conf" }
        val said = Properties().apply { file.reader().use { load(it) } }
        val strange = said.stringPropertyNames() - CONF
        require(strange.isEmpty()) { "module.conf of ${folder.name}: nobody reads $strange" }
        require(said["name"] == folder.name) { "module.conf of ${folder.name} has the name ${said["name"]}" }
        return said
    }

    private fun words(conf: Properties, key: String) = conf.getProperty(key, "").split(' ').filter { it.isNotEmpty() }

    companion object {
        /**
         * What a test compiles with: a test takes any shared module of apps/core, so all that these name, what the recipes [recipes] name (the
         * module's own, and the Store's where its sources are compiled).
         */
        fun testLibraries(root: File, os: File, recipes: List<File>): List<String> {
            val all = recipes.map { Recipe(root, os, it) }
            val shared = File(os, "apps/core").listFiles().orEmpty().sorted()
            return (all.flatMap { it.libraries() } + all.firstOrNull()?.needed(shared).orEmpty()).distinct()
        }

        /** The words of a recipe, and how many more each of them needs. */
        private val WORDS = mapOf("app" to 1, "module" to 1, "take" to 2, "library" to 1, "file" to 2, "top" to 1, "skip" to 1)
        private val CONF = setOf("name", "package", "packages", "depends", "libraries", "body")
        /** Of a shared module never in a package. */
        private val NEVER = listOf("module.conf", "README*.md", "CONTRACT.md", "test/", "tools/", "image/", "share/")

        /** `*` stands for any text, also with a `/` in it. */
        private fun matches(pattern: String, path: String): Boolean = Regex(pattern.split('*').joinToString(".*") { Regex.escape(it) }).matches(path)

        /** A folder comes with a `/` at its end. */
        private fun skipped(path: String, patterns: List<String>): Boolean = patterns.any {
            if (it.endsWith("/")) path.startsWith(it) else matches(it, if ('/' in it) path else path.substringAfterLast('/'))
        }

        /** Every file below [folder] that is not left out, by its path there, in the order of the paths. */
        private fun walk(folder: File, skips: List<String>): Map<String, File> {
            fun path(file: File) = file.relativeTo(folder).invariantSeparatorsPath
            return folder.walkTopDown().onEnter { it == folder || !skipped(path(it) + "/", skips) }.filter { it.isFile }.associateBy(::path).filterKeys { !skipped(it, skips) }.toSortedMap()
        }
    }
}
