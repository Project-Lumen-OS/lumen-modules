// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import groovy.json.JsonSlurper
import java.io.File
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

/** The way of a module into the catalog: which Core it needs, who gets it, what the Store would refuse, and a module that is made anew. */
class StoreTest {
    private val root: File = File("..").canonicalFile

    // ------------------------------------------------------------------ the level of Lumen Core

    private val levels = CoreLevels(listOf("# a comment", "", "info\t1", "light.dim\t2", "settings.put\t2\tnote.=5", "rows.value\t4", "cec.info\t8", "cec.send\t9", "kmod.param\t7\tkeys=15", "kmod.load\t7"))

    @Test fun `a module needs the highest level of what it names`() {
        assertEquals(listOf(4, 2), levels.of("a/B", setOf("light.dim", "rows.value", "something")).map { it.level }.sortedDescending())
        assertEquals(emptyList<CoreLevel>(), levels.of("a/B", setOf("light", "keys", "ligh")))
    }

    @Test fun `an argument can be younger than its operation`() {
        assertEquals(listOf(7), levels.of("a/B", setOf("kmod.param")).map { it.level })
        assertEquals(listOf(7, 15), levels.of("a/B", setOf("kmod.param", "keys")).map { it.level }.sorted())
    }

    @Test fun `an operation that is put together counts by its capability`() = assertEquals(listOf(8), levels.of("a/B", setOf("cec.")).map { it.level })

    /** A class below [above]. With [word] or [call] it has a method that names the text and calls the method of the same name there, as javac writes it. */
    private fun type(name: String, above: String = "java/lang/Object", word: String? = null, call: String? = null) = name to ClassWriter(0).run {
        visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, above, null)
        if (word != null || call != null) visitMethod(Opcodes.ACC_PUBLIC, "go", "()V", null, null).run {
            visitCode()
            if (word != null) visitLdcInsn(word)
            if (call != null) visitMethodInsn(Opcodes.INVOKEVIRTUAL, call, "go", "()V", false)
            visitInsn(Opcodes.RETURN)
            visitMaxs(1, 1)
            visitEnd()
        }
        visitEnd()
        toByteArray()
    }

    private fun jar(folder: Path, vararg types: Pair<String, ByteArray>): File = folder.resolve("classes.jar").toFile().also { file ->
        java.util.zip.ZipOutputStream(file.outputStream()).use { zip -> for ((name, code) in types) { zip.putNextEntry(java.util.zip.ZipEntry("$name.class")); zip.write(code); zip.closeEntry() } }
    }

    @Test fun `what a published version says to Core is written down once and stays`(@TempDir folder: Path) {
        val protocol = "    public static final String KEY_PERMILLE = \"permille\", KEY_BUSY = \"busy\";\n    static final String CAP_LIGHT = \"light\";\n"
        // the class of the protocol lies in most packages and has every word of it
        val classes = jar(folder, type("org/lumen/moduleapi/CoreProtocol", word = "light"), type("a/One", word = "light.dim"), type("a/Two", word = "permille"), type("a/Three", word = "its own word"))
        val row = Published.row("night", "1.1", classes, listOf("# a comment", "light.dim\t2", "light.off\t2"), protocol)
        assertEquals("night\t1.1\tlight.dim\tpermille", row)
        val now = listOf("# a comment", "night\t1.0\tlight.off\t", "sound\t2.0\t\t")
        assertEquals(listOf(now[0], now[1], row, now[2]), Published.with(now, listOf(row)))
        assertEquals(now, Published.with(now, listOf("night\t1.0\tlight.dim\tpermille")))
        assertEquals(now + "new\t1.0\t\t", Published.with(now, listOf("new\t1.0\t\t")))
    }

    /** Of the SDK only what the module calls: its service asks for the picture HUD whether the module has something for it or not. */
    @Test fun `what stands behind a call into the SDK counts, and what the SDK does by itself does not`(@TempDir folder: Path) {
        val sdk = arrayOf(type("org/lumen/moduleapi/Port", word = "settings.put", call = "org/lumen/moduleapi/Protocol"), type("org/lumen/moduleapi/Protocol", word = "note."),
            type("org/lumen/moduleapi/Link", above = "org/lumen/moduleapi/Port"), type("org/lumen/moduleapi/Service", word = "kmod.load"))
        assertEquals(CoreLevel(5, "settings.put with note. in Mine"), levels.of(jar(folder, *sdk, type("a/Mine", call = "org/lumen/moduleapi/Link")), emptySet()).first())
        assertEquals(emptyList<CoreLevel>(), levels.of(jar(folder, *sdk, type("a/Mine", word = "something")), emptySet()))
        assertEquals(listOf(7, 4), levels.of(jar(folder, *sdk), setOf("lumen_module/rows.tsv", "lumen_kmod/kmod.rows")).map { it.level })
    }

    // ------------------------------------------------------------------ who gets a version

    private val images = StoreImage.read(listOf("# model version code core_api recipe core",
        "g0111\t1.0.10-beta34\t34\t7\thost\tno", "g0111\t1.0.10-beta35\t35\t12\thost\tno", "g0111\t1.0.10-beta36\t36\t13\thost\tno", "g0111\t1.0.10-beta37\t37\t15\thost\tnext",
        "g0168\t1.0.10-beta1\t1\t13\thost\tno", "g0082\t1.1.0-beta20\t120\t13\tcore\tyes"))
    private val plan = StorePlan(images, listOf(Triple("g0111", 34, 13)))

    @Test fun `the oldest image is the first one whose Core is new enough, or can become it`() {
        assertEquals(34, plan.first("g0111", 13)?.os?.code)                     // by the Core from the Store
        assertEquals(35, StorePlan(images, emptyList()).first("g0111", 12)?.os?.code)
        assertEquals("1.0.10-beta37", plan.first("g0111", 15)?.os?.version)     // no Core of the catalog has the level
        assertEquals(false, plan.first("g0111", 15)?.out)
        assertEquals(null, plan.first("g0111", 16))
    }

    @Test fun `a recipe stands for the models that the catalog has a Core for`() = assertEquals(listOf("g0111", "g0082"), plan.models(listOf("host", "g0082", "g0111")))

    /** Nobody loses a version that his own Core can run because a newer one asks for more. */
    @Test fun `an older version stays for the images that cannot run the new one by themselves`() {
        val new = StoreBuild(7, 34, 13, listOf("g0111"))
        assertEquals(listOf("g0111"), plan.keeps(StoreBuild(6, 35, 4, listOf("g0111")), listOf(new)))
        assertEquals(emptyList<String>(), plan.keeps(StoreBuild(6, 36, 4, listOf("g0111")), listOf(new)))        // its images all have the new one
        assertEquals(emptyList<String>(), plan.keeps(StoreBuild(3, 35, 4, listOf("g0111")), listOf(new, StoreBuild(6, 35, 4, listOf("g0111")))))
        assertEquals(listOf("g0111"), plan.keeps(StoreBuild(3, 34, 4, listOf("g0111")), listOf(new, StoreBuild(6, 35, 4, listOf("g0111")))))
        assertEquals(listOf("g0999"), plan.keeps(StoreBuild(6, 1, 4, listOf("g0999")), listOf(new)))             // a model without a table is left alone
    }

    // ------------------------------------------------------------------ what a module says of itself

    private fun entry(edit: (String) -> String) = StoreEntry("x", JsonSlurper().parseText(edit(File(root, "template/module/${StoreEntry.FILE}").readText())) as Map<*, *>)
    private fun refused(why: String, edit: (String) -> String) = assertTrue(why in "${assertThrows(IllegalArgumentException::class.java) { entry(edit) }.message}")

    @Test fun `what the Store or its reader would trip over is said before`() {
        assertEquals("system", entry { it }.category)
        refused("category") { it.replace("\"system\"", "\"apps\"") }
        refused("icon") { it.replace("\"info\"", "\"In Fo\"") }
        refused("English and Russian") { it.replace("\"ru\"", "\"uk\"") }
        refused("long dash") { it.replace("Says under its row", "Says \u2014 under its row") }
        refused("401") { it.replace("Says under its row which signal the projector shows. Off until you turn it on. It changes nothing.", "a".repeat(401)) }
        refused("nobody reads") { it.replace("\"icon\"", "\"colour\": 1, \"icon\"") }
        refused("core has a level") { it.replace("\"icon\"", "\"core\": {\"level\": 13}, \"icon\"") }
    }

    @Test fun `the texts about a version are the table below its head`(@TempDir folder: Path) {
        folder.resolve("CHANGELOG.md").toFile().writeText("# X\n\n## What the Store says about 1.1\n\n| language | text |\n|---|---|\n| en | A. |\n| pt-BR | B. |\n| ru | C. |\n\n## What the Store says about 1.0\n\n| en | old |\n| ru | old |\n")
        assertEquals(mapOf("en" to "A.", "pt-rBR" to "B.", "ru" to "C."), StoreEntry.changes(folder.toFile(), "1.1"))
        assertEquals(null, StoreEntry.changes(folder.toFile(), "1.2"))
    }

    @Test fun `a catalog is written as the live one is`() {
        val text = "{\n \"format\": 4,\n \"modules\": [\n  {\n   \"name\": \"a\\\"b\\tc\\nd\\u0001\",\n   \"on\": true,\n   \"none\": []\n  }\n ]\n}"
        assertEquals(text, CatalogJson.write(JsonSlurper().parseText(text)))
    }

    // ------------------------------------------------------------------ a new module

    @Test fun `a new module has no name of the template left, and its recipe holds together`(@TempDir folder: Path) {
        val names = ModuleNames("scene-light", "Scene light")
        val tree = folder.toFile()
        val shared = mapOf("module.conf" to "name=lumen-module-api\n", "src/org/lumen/moduleapi/ModuleService.java" to "", "test/NotInThePackage.java" to "")
        val os = File(tree, "lumen-os")
        for ((name, text) in shared) File(os, "apps/core/lumen-module-api/$name").apply { parentFile.mkdirs() }.writeText(text)
        val module = File(tree, "apps/modules/scene-light")
        assertTrue(NewModule.copy(File(root, "template/module"), module, names) > 10)
        for (file in module.walkTopDown().filter { it.isFile }) {
            assertTrue("xample" !in file.path, file.path)
            assertEquals(emptyList<String>(), file.readLines().filter { Regex("[Ee]xample|template").containsMatchIn(it) }, file.path)
        }
        val recipe = Recipe(tree, os, File(module, "app.layers"))
        assertEquals("LumenModuleSceneLight", recipe.app)
        val files = recipe.assemble().keys
        assertTrue("src/org/lumen/module/scenelight/SceneLightService.java" in files, "$files")
        assertTrue("src/org/lumen/moduleapi/ModuleService.java" in files && files.none { "NotInThePackage" in it || "module.conf" in it }, "$files")
        assertTrue("package=\"org.lumen.module.scenelight\"" in File(module, "AndroidManifest.xml").readText())
        assertTrue("row\tdeveloper\tscene_light_signal\ttoggle\tscene_light_signal" in File(module, "assets/lumen_module/rows.tsv").readText())
        assertEquals("Scene light", StoreEntry.of(module)?.name?.get("en"))
    }

    @Test fun `a recipe takes a text of a shared module in every language`(@TempDir folder: Path) {
        val root = folder.toFile()
        for (name in listOf("res/values/a.xml", "res/values-ru/a.xml", "res/values-ru/b.xml", "src/A.java")) File(root, "os/apps/core/lumen-menu/$name").apply { parentFile.mkdirs() }.writeText("")
        fun files(line: String) = Recipe(root, File(root, "os"), File(root, "app.layers").apply { writeText("app A\n$line\n") }).assemble().keys
        assertEquals(setOf("res/values/a.xml", "res/values-ru/a.xml"), files("take lumen-menu res/values*/a.xml"))
        assertThrows(IllegalArgumentException::class.java) { files("take lumen-menu res/values*/c.xml") }
    }

    @Test fun `a recipe names a library, and so does a shared module`(@TempDir folder: Path) {
        val root = folder.toFile()
        File(root, "os/apps/core/lumen-web/module.conf").apply { parentFile.mkdirs() }.writeText("name=lumen-web\nlibraries=two one\n")
        fun libraries(lines: String) = Recipe(root, File(root, "os"), File(root, "app.layers").apply { writeText("app A\n$lines\n") }).libraries()
        assertEquals(listOf("one", "two"), libraries("library one\nmodule lumen-web"))
        assertEquals(emptyList<String>(), libraries("top A"))
    }

    @Test fun `a name that cannot be one is refused`() {
        for (id in listOf("", "Scene", "scene_light", "scene--light", "-a", "example", "ab")) assertThrows(IllegalArgumentException::class.java) { ModuleNames(id, "Scene light") }
        assertThrows(IllegalArgumentException::class.java) { ModuleNames("scene-light", "") }
    }
}
