// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * One UNSIGNED module APK from an assembled tree, with the Android SDK's own tools and no Android Gradle Plugin (the
 * steps of the Lumen OS APK build, minus the signature):
 *   aapt2 compile + link (android-34, min/target SDK 34, fonts stored) -> javac (-source/-target 17 against Android's
 *   own java.base as a --system image and android.jar) -> classes.jar in path order -> d8 (--min-api 34) -> the dex
 *   files stored -> zipalign.
 * A release build of the same sources is made and signed by the owner with the Lumen module key, off line; this one
 * proves the module builds and is what a reviewer installs nowhere (an unsigned APK does not install).
 */
class ModuleApk(private val sdk: File, private val buildTools: String, private val platform: String,
                private val javaHome: File, private val cache: File, private val hiddenList: File?,
                private val log: (String) -> Unit) {
    private val bt = File(sdk, "build-tools/$buildTools")
    private val androidJar = File(sdk, "platforms/$platform/android.jar")
    private val coreJar = File(sdk, "platforms/$platform/core-for-system-modules.jar")

    fun build(tree: File, work: File, apk: File, versionCode: String, versionName: String) {
        for (f in listOf(androidJar, coreJar, File(bt, "aapt2"), File(bt, "d8"), File(bt, "zipalign"))) {
            if (!f.exists()) throw IllegalStateException("missing $f: install platforms;$platform and build-tools;$buildTools " +
                "with sdkmanager (ANDROID_HOME=${sdk.path})")
        }
        val manifest = File(tree, "AndroidManifest.xml")
        if (!manifest.isFile) throw IllegalStateException("the module has no AndroidManifest.xml")
        work.deleteRecursively()
        work.mkdirs()
        val src = File(tree, "src")
        val hasCode = src.isDirectory && src.walk().any { it.isFile && it.name.endsWith(".java") }

        // 1) resources
        val res = File(tree, "res")
        val link = mutableListOf(File(bt, "aapt2").path, "link", "-o", File(work, "base.apk").path, "-I", androidJar.path,
            "--manifest", manifest.path, "--min-sdk-version", "34", "--target-sdk-version", "34",
            "--version-code", versionCode, "--version-name", versionName, "-0", ".ttf", "-0", ".otf", "-0", ".ttc")
        if (res.isDirectory && res.walk().any { it.isFile }) {
            run(listOf(File(bt, "aapt2").path, "compile", "--dir", res.path, "-o", File(work, "res.zip").path))
        }
        if (File(tree, "assets").isDirectory) link += listOf("-A", File(tree, "assets").path)
        if (hasCode) link += listOf("--java", File(work, "gen").path)
        val extra = File(tree, "R_EXTRA_PACKAGES")
        if (hasCode && extra.isFile) {
            val xp = extra.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.joinToString(":")
            if (xp.isNotEmpty()) link += listOf("--extra-packages", xp)
        }
        if (File(work, "res.zip").isFile) link += File(work, "res.zip").path
        run(link)

        // 2) code
        val dex = ArrayList<File>()
        if (hasCode) {
            val sysmod = systemImage()
            val hidden = if (hiddenList != null && hiddenList.isFile) synchronized(LOCK) {
                HiddenApi.jar(androidJar, hiddenList, File(cache, "hidden-api-$platform.jar"))
            } else null
            val cp = listOfNotNull(hidden?.path, androidJar.path).joinToString(File.pathSeparator)
            val sources = javaFiles(src) + javaFiles(File(work, "gen"))
            File(work, "sources.txt").writeText(sources.joinToString("") { "\"${it.path}\"\n" })
            File(work, "classes").mkdirs()
            run(listOf(File(javaHome, "bin/javac").path, "--system", sysmod.path, "-XDstringConcat=inline", "-source", "17",
                "-target", "17", "-encoding", "UTF-8", "-proc:none", "-g", "-Xlint:-options", "-nowarn", "-classpath",
                cp, "-d", File(work, "classes").path, "@" + File(work, "sources.txt").path))
            classesJar(File(work, "classes"), File(work, "classes.jar"))
            File(work, "dex").mkdirs()
            run(listOf(File(bt, "d8").path, "--release", "--min-api", "34", "--lib", androidJar.path, "--output",
                File(work, "dex").path, File(work, "classes.jar").path))
            dex += (File(work, "dex").listFiles() ?: emptyArray()).filter { it.name.matches(Regex("classes\\d*\\.dex")) }
                .sortedBy { it.name }
            if (dex.isEmpty()) throw IllegalStateException("d8 produced no classes.dex")
        }
        if (File(tree, "lib").isDirectory) throw IllegalStateException("native libraries (lib/) are not supported in modules")

        // 3) the dex files stored next to aapt2's entries, then zipalign
        val joined = File(work, "joined.apk")
        ZipFile(File(work, "base.apk")).use { z ->
            ZipOutputStream(joined.outputStream().buffered()).use { out ->
                for (e in z.entries().toList()) {
                    val n = ZipEntry(e.name)
                    val data = z.getInputStream(e).readBytes()
                    if (e.method == ZipEntry.STORED) stored(n, data)
                    n.time = e.time
                    out.putNextEntry(n)
                    out.write(data)
                    out.closeEntry()
                }
                for (d in dex) {
                    val data = d.readBytes()
                    val n = ZipEntry(d.name)
                    stored(n, data)
                    n.timeLocal = java.time.LocalDateTime.of(1981, 1, 1, 1, 1, 2)
                    out.putNextEntry(n)
                    out.write(data)
                    out.closeEntry()
                }
            }
        }
        apk.parentFile.mkdirs()
        run(listOf(File(bt, "zipalign").path, "-p", "-f", "4", joined.path, apk.path))
        run(listOf(File(bt, "zipalign").path, "-c", "-p", "4", apk.path))
        log("${apk.name}: ${apk.length()} bytes (unsigned)")
    }

    private fun stored(e: ZipEntry, data: ByteArray) {
        val crc = CRC32()
        crc.update(data)
        e.method = ZipEntry.STORED
        e.size = data.size.toLong()
        e.compressedSize = data.size.toLong()
        e.crc = crc.value
    }

    /** Android's java.base (core-for-system-modules.jar) as a javac --system image, built once per JDK and platform. */
    private fun systemImage(): File = synchronized(LOCK) { systemImageLocked() }

    private fun systemImageLocked(): File {
        val jv = capture(listOf(File(javaHome, "bin/jlink").path, "--version")).trim().substringBefore('.')
        val sysmod = File(cache, "system-modules-$platform-jdk$jv")
        if (File(sysmod, "lib/modules").isFile && File(sysmod, "lib/jrt-fs.jar").isFile) return sysmod
        log("building the javac system image $sysmod (one time)")
        val w = Files.createTempDirectory(cache.apply { mkdirs() }.toPath(), "sysmod").toFile()
        try {
            val cls = File(w, "cls")
            listOf(cls, File(w, "mi"), File(w, "jmods")).forEach { it.mkdirs() }
            run(listOf(File(javaHome, "bin/jar").path, "xf", coreJar.path), cls)
            File(cls, "META-INF").deleteRecursively()
            val pkgs = cls.walk().filter { it.isFile && it.name.endsWith(".class") }
                .map { it.parentFile.relativeTo(cls).path.replace('/', '.') }.toSortedSet()
            File(w, "mi/module-info.java").writeText("module java.base {\n" + pkgs.joinToString("") { "    exports $it;\n" } + "}\n")
            run(listOf(File(javaHome, "bin/javac").path, "--system=none", "--patch-module=java.base=${coreJar.path}", "-d",
                cls.path, File(w, "mi/module-info.java").path))
            run(listOf(File(javaHome, "bin/jmod").path, "create", "--module-version", jv, "--target-platform", "LINUX-OTHER",
                "--class-path", cls.path, File(w, "jmods/java.base.jmod").path))
            val tmp = File(sysmod.path + ".tmp")
            tmp.deleteRecursively()
            run(listOf(File(javaHome, "bin/jlink").path, "--module-path", File(w, "jmods").path, "--add-modules", "java.base",
                "--output", tmp.path, "--disable-plugin", "system-modules"))
            File(javaHome, "lib/jrt-fs.jar").copyTo(File(tmp, "lib/jrt-fs.jar"), overwrite = true)
            sysmod.deleteRecursively()
            if (!tmp.renameTo(sysmod)) throw IllegalStateException("cannot move $tmp to $sysmod")
        } finally {
            w.deleteRecursively()
        }
        return sysmod
    }

    private fun javaFiles(dir: File): List<File> =
        if (!dir.isDirectory) emptyList()
        else dir.walk().filter { it.isFile && it.name.endsWith(".java") }.sortedBy { it.relativeTo(dir).path }.toList()

    private fun classesJar(dir: File, jar: File) {
        val files = dir.walk().filter { it.isFile }.map { it.relativeTo(dir).path to it }.sortedBy { it.first }.toList()
        if (files.isEmpty()) throw IllegalStateException("javac produced no class files")
        ZipOutputStream(jar.outputStream().buffered()).use { z ->
            for ((name, f) in files) {
                val e = ZipEntry(name)
                e.timeLocal = java.time.LocalDateTime.of(1981, 1, 1, 1, 1, 2)
                z.putNextEntry(e)
                z.write(f.readBytes())
                z.closeEntry()
            }
        }
    }

    private fun run(cmd: List<String>, dir: File? = null) {
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        if (dir != null) pb.directory(dir)
        pb.environment()["JAVA_HOME"] = javaHome.path
        pb.environment()["PATH"] = File(javaHome, "bin").path + File.pathSeparator + (System.getenv("PATH") ?: "")
        val p = pb.start()
        val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
        if (p.waitFor() != 0) throw IllegalStateException("${File(cmd[0]).name} failed:\n$out")
    }

    private fun capture(cmd: List<String>): String {
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
        if (p.waitFor() != 0) throw IllegalStateException("${cmd.joinToString(" ")} failed: $out")
        return out
    }

    companion object {
        /** the module builds run side by side in one Gradle process: one of them makes the shared system image */
        private val LOCK = Any()
    }
}
