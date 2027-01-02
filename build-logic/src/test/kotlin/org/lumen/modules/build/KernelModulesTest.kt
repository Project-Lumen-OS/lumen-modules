// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import org.gradle.api.GradleException
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** A package has every kernel module that its table names, or there is no package. */
class KernelModulesTest {
    @TempDir lateinit var dir: File
    private val code = "the code of a curve".toByteArray()
    private val sha256 by lazy { sha256(File(dir, "code").apply { writeBytes(code) }) }
    private val asked = mutableListOf<String>()
    private val tree get() = File(dir, "tree")
    private val ko get() = File(tree, "assets/lumen_kmod/curve_k1.ko")

    private fun rows(vararg rows: String) = File(tree, KernelModules.ROWS).apply { parentFile.mkdirs() }.writeText(rows.joinToString("") { "$it\n" })
    private fun lock(address: String = "https://x/curve_k1.ko", of: String = sha256, name: String = "curve_k1.ko") =
        File(dir, "inputs.lock").apply { writeText("# the files\nname\tfile\tsize\tsha256\tcontent-size\tcontent-sha256\tlicence\taddress\tpurpose\ncurve\t$name\t${code.size}\t$of\t-\t-\tGPL-2.0\t$address\tthe curve\n") }
    private fun bring(lock: File = lock(), gives: ByteArray = code) = KernelModules(lock, File(dir, "kept")) { asked += it; gives }.bring(tree)
    private fun refused(why: String, go: () -> Unit) = assertThrows(GradleException::class.java, go).message!!.let { assertTrue(why in it, it) }

    @Test fun `what the table names comes from the address that Lumen OS has for it, and only once`() {
        rows("# a curve", "ko curve k1 lumen_kmod/curve_k1.ko $sha256 api=1 params=mode")
        bring()
        assertArrayEquals(code, ko.readBytes())
        tree.deleteRecursively()
        rows("ko curve k1 lumen_kmod/curve_k1.ko $sha256")
        bring()
        assertArrayEquals(code, ko.readBytes())
        assertEquals(listOf("https://x/curve_k1.ko"), asked)
    }

    @Test fun `a package without a table asks for nothing`() {
        tree.mkdirs()
        bring(File(dir, "no lock"))
        assertEquals(emptyList<String>(), asked)
    }

    @Test fun `a package that would lack one, or have another one, is not built`() {
        val row = "ko curve k1 lumen_kmod/curve_k1.ko $sha256"
        rows(row)
        refused("has no such file") { bring(lock(name = "curve_k2.ko")) }
        refused("in inputs.lock of Lumen OS, and") { bring(lock(of = "0".repeat(64))) }
        refused("has no address") { bring(lock(address = "-")) }
        refused("gives another file") { bring(gives = byteArrayOf(1)) }
        assertFalse(ko.exists())
        ko.writeBytes(byteArrayOf(2))
        refused("and ${KernelModules.ROWS} names $sha256") { bring() }
        rows("curve k1 lumen_kmod/curve_k1.ko")
        refused("is no row of a kernel module") { bring() }
    }

    /** The row of Lumen HDR in the Lumen OS that the add-ons are built with. */
    @Test fun `Lumen OS has a file for every kernel module that it names`() {
        val os = listOfNotNull(System.getProperty("lumen.os"), "../build/lumen-os").map { File(it) }.firstOrNull { File(it, "inputs.lock").isFile } ?: return
        val lock = File(os, "inputs.lock").readLines().map { it.split('\t') }.filter { it.size > 7 }.associate { it[1] to it[3] }
        val tables = File(os, "vendors").walk().filter { it.path.endsWith(KernelModules.ROWS) }.toList()
        for (row in tables.flatMap { it.readLines() }.filter { it.startsWith("ko ") }.map { it.split(' ') }) assertEquals(row[4], lock[row[3].substringAfterLast('/')], row[3])
    }
}
