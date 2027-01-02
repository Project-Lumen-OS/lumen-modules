// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.Duration
import org.gradle.api.GradleException

/**
 * The kernel modules that a package brings. Its table [ROWS] names each of them with its SHA-256, and Git holds none of them. So the build brings every one: the
 * address stands in `inputs.lock` of Lumen OS, in the row with the same file name and the same SHA-256. A package that lacks one is not built. Lumen Core would call
 * it damaged on the projector, as it did with Lumen HDR 1.3 and 1.4, which were built where the file was not there.
 */
internal class KernelModules(private val lock: File, private val kept: File, private val get: (String) -> ByteArray = ::download) {
    /** Lays what the table of [tree] names beside it. */
    fun bring(tree: File) {
        val table = File(tree, ROWS).takeIf { it.isFile } ?: return
        val rows = table.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.map { it.split(Regex("\\s+")) }
        for (row in rows) {
            if (row.size < 5 || row[0] != "ko") throw GradleException("$ROWS: '${row.joinToString(" ")}' is no row of a kernel module")
            val (asset, sha256) = row[3] to row[4]
            val to = File(tree, "assets/$asset")
            if (!to.isFile) file(asset.substringAfterLast('/'), sha256).copyTo(to)
            if (sha256(to) != sha256) throw GradleException("$asset has the SHA-256 ${sha256(to)}, and $ROWS names $sha256")
        }
    }

    /** The file [name] in [kept], from before or brought now. */
    private fun file(name: String, sha256: String): File {
        val place = File(kept, sha256)
        if (place.isFile && sha256(place) == sha256) return place
        val row = lock.readLines().filter { !it.startsWith("#") }.map { it.split('\t') }.firstOrNull { it.size > 7 && it[1] == name }
            ?: throw GradleException("$ROWS names $name, and ${lock.name} of Lumen OS has no such file")
        if (row[3] != sha256) throw GradleException("$name is ${row[3]} in ${lock.name} of Lumen OS, and $ROWS names $sha256")
        if (row[7] == "-") throw GradleException("${lock.name} of Lumen OS has no address for $name")
        kept.mkdirs()
        val fresh = File.createTempFile(name, ".part", kept)
        try {
            fresh.writeBytes(get(row[7]))
            if (sha256(fresh) != sha256) throw GradleException("${row[7]} gives another file than ${lock.name} says")
            Files.move(fresh.toPath(), place.toPath(), REPLACE_EXISTING)
        } finally {
            fresh.delete()
        }
        return place
    }

    companion object {
        const val ROWS = "assets/lumen_kmod/kmod.rows"
        private const val TRIES = 4

        private fun download(address: String): ByteArray {
            val client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build()
            val ask = HttpRequest.newBuilder(URI(address)).timeout(Duration.ofMinutes(2)).build()
            var why = ""
            for (n in 1..TRIES) {
                try {
                    val answer = client.send(ask, HttpResponse.BodyHandlers.ofByteArray())
                    if (answer.statusCode() == 200) return answer.body()
                    why = "it answers ${answer.statusCode()}"
                    if (answer.statusCode() == 404) break
                } catch (e: IOException) {
                    why = "$e"
                }
                if (n < TRIES) Thread.sleep(2000L * n)
            }
            throw GradleException("$address cannot be read: $why")
        }
    }
}
