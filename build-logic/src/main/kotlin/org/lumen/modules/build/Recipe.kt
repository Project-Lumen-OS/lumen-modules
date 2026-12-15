// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.nio.file.FileSystems

/**
 * The source tree of one module APK from its recipe (the module folder's app.layers), the same rules as the Lumen OS
 * build (tools/devices/assemble_app.py there) for what a module recipe may say:
 *
 *   app NAME              the APK name (LumenModuleClipGuard)
 *   module NAME|PATH      a shared source module of this repository: apps/core/NAME, else vendors/<vendor>/modules/NAME
 *                         (or PATH when the word has a '/'); its module.conf names it (name=, package=, depends=). Its
 *                         module.conf, README*.md, CONTRACT.md, *.tsv outside assets/, test/, tools/, image/ and share/
 *                         never enter the APK
 *   file SRC DEST         one file of the repository (SRC) at DEST in the APK tree
 *   top DIR               the module folder itself (its files win over nothing: a top file may not shadow a base file)
 *   skip PATTERN          never in the tree: DIR/ (a folder at the top of a layer), a pattern with '/' (on the path) or a
 *                         file name pattern (at any depth)
 *   drop PATTERN          remove a base file (an exact path, DIR/ or a pattern); must remove something
 *   version CODE NAME     the version when the manifest names none
 *
 * Paths are relative to the repository root. Errors are collected and thrown together.
 */
class Recipe(val root: File, val file: File) {
    var app = ""
    var top: String? = null
    var versionCode: String? = null
    var versionName: String? = null
    val skips = ArrayList<String>()
    private val bases = ArrayList<Triple<String, String, String>>()   // kind, a, b
    private val drops = ArrayList<String>()

    init {
        for ((n, raw) in file.readLines().withIndex()) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val w = line.split(Regex("\\s+"))
            val where = "${file.relativeTo(root).path}:${n + 1}"
            fun arg(i: Int) = w.getOrNull(i) ?: throw IllegalArgumentException("$where: '${w[0]}' needs more words")
            when (w[0]) {
                "app" -> app = arg(1)
                "module" -> bases += Triple("module", arg(1), where)
                "file" -> bases += Triple("file", arg(1), arg(2))
                "top" -> top = arg(1).trimEnd('/')
                "skip" -> skips += w.drop(1)
                "drop" -> drops += arg(1)
                "version" -> { versionCode = arg(1); versionName = arg(2) }
                else -> throw IllegalArgumentException("$where: '${w[0]}' is not a module recipe word here " +
                    "(app, module, file, top, skip, drop, version)")
            }
        }
        if (app.isEmpty()) throw IllegalArgumentException("${file.path}: no 'app NAME' line")
    }

    /** {path in the APK tree: source file}. */
    fun assemble(): Map<String, File> {
        val errors = ArrayList<String>()
        val base = LinkedHashMap<String, File>()
        val origin = HashMap<String, String>()
        val moduleNames = bases.filter { it.first == "module" }.map { it.second.substringAfterLast('/') }.toSet()
        for ((kind, a, b) in bases) {
            if (kind == "module") {
                val dir = moduleDir(a)
                val folder = File(root, dir)
                if (!folder.isDirectory) { errors += "$b: no module folder $dir"; continue }
                val conf = moduleConf(folder, errors) ?: continue
                for (dep in (conf["depends"] ?: "").split(' ').filter { it.isNotBlank() }) {
                    if (dep !in moduleNames) errors += "$b: module $dir depends on $dep, which this recipe does not name"
                }
                for ((rel, src) in walk(folder, skips + MODULE_SKIPS)) {
                    if (!rel.startsWith("assets/") && glob("*.tsv", rel.substringAfterLast('/'))) continue
                    if (rel in base) errors += "$b: $rel is given by two bases (${origin[rel]} and $dir)"
                    base[rel] = src
                    origin[rel] = dir
                }
            } else {
                val src = File(root, a)
                if (!src.isFile) { errors += "${file.name}: no file $a"; continue }
                if (b in base) errors += "${file.name}: $b is given by two bases"
                base[b] = src
                origin[b] = a
            }
        }
        for (d in drops) {
            val hit = base.keys.filter { dropMatches(it, d) }
            if (hit.isEmpty()) errors += "${file.name}: drop $d removes nothing"
            hit.forEach { base.remove(it) }
        }
        val out = LinkedHashMap(base)
        val t = top
        if (t != null) {
            val dir = File(root, t)
            if (!dir.isDirectory) errors += "${file.name}: no top folder $t"
            else for ((rel, src) in walk(dir, skips)) {
                if (rel in base) errors += "$t/$rel shadows $rel of ${origin[rel]}: give it another name"
                out[rel] = src
            }
        }
        if (errors.isNotEmpty()) throw IllegalArgumentException(errors.joinToString("\n"))
        return out
    }

    private fun moduleDir(name: String): String {
        if ('/' in name) return name.trimEnd('/')
        if (File(root, "apps/core/$name").isDirectory) return "apps/core/$name"
        val v = File(root, "vendors").listFiles()?.sortedBy { it.name }?.firstOrNull { File(it, "modules/$name").isDirectory }
        return if (v != null) "vendors/${v.name}/modules/$name" else "apps/core/$name"
    }

    private fun moduleConf(folder: File, errors: MutableList<String>): Map<String, String>? {
        val f = File(folder, "module.conf")
        if (!f.isFile) { errors += "module ${folder.relativeTo(root).path} has no module.conf"; return null }
        val m = HashMap<String, String>()
        for (line in f.readLines()) {
            val l = line.trim()
            if (l.isEmpty() || l.startsWith("#")) continue
            val k = l.substringBefore('=', "")
            if (k !in setOf("name", "package", "packages", "depends", "body")) {
                errors += "${f.relativeTo(root).path}: cannot read '$l'"
                return null
            }
            m[k] = l.substringAfter('=').trim()
        }
        if (m["name"] != folder.name) errors += "${f.relativeTo(root).path}: name=${m["name"]}, the folder is ${folder.name}"
        return m
    }

    companion object {
        val MODULE_SKIPS = listOf("module.conf", "README*.md", "CONTRACT.md", "test/", "tools/", "image/", "share/")

        fun glob(pattern: String, name: String): Boolean =
            FileSystems.getDefault().getPathMatcher("glob:$pattern").matches(java.nio.file.Paths.get(name))

        /** fnmatch as Python's: '*' crosses '/'. */
        fun fnmatch(pattern: String, s: String): Boolean {
            val sb = StringBuilder()
            for (ch in pattern) sb.append(when (ch) {
                '*' -> ".*"
                '?' -> "."
                else -> Regex.escape(ch.toString())
            })
            return Regex(sb.toString()).matches(s)
        }

        fun skipped(rel: String, patterns: List<String>): Boolean {
            val name = rel.substringAfterLast('/')
            for (p in patterns) {
                if (p.endsWith("/")) { if (rel.startsWith(p)) return true }
                else if ('/' in p) { if (fnmatch(p, rel)) return true }
                else if (fnmatch(p, name)) return true
            }
            return false
        }

        fun dropMatches(rel: String, p: String): Boolean =
            if (p.endsWith("/")) rel.startsWith(p) else rel == p || fnmatch(p, rel)

        /** {relative path: file} of every file under DIR without skipped paths, in path order. */
        fun walk(dir: File, patterns: List<String>): Map<String, File> {
            val out = sortedMapOf<String, File>()
            fun visit(d: File, rd: String) {
                for (f in (d.listFiles() ?: emptyArray()).sortedBy { it.name }) {
                    if (f.isDirectory) {
                        if (!skipped("$rd${f.name}/", patterns)) visit(f, "$rd${f.name}/")
                    } else if (!skipped(rd + f.name, patterns)) {
                        out[rd + f.name] = f
                    }
                }
            }
            visit(dir, "")
            return out
        }
    }
}
