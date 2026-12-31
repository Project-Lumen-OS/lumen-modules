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

    /** Such a module goes to the projectors with an older Core too, so nobody may forget one there that it cannot do without. */
    @Test fun `an operation that the module gets along without asks for no newer Core`(@TempDir folder: Path) {
        val table = listOf("rows.value\t4", "color.info\t12", "color.label\t19", "color.more\t20")
        val classes = jar(folder, type("a/One", word = "color.info"), type("a/Two", word = "color.label"))
        fun need(vararg without: String) = CoreLevels.asked(table, classes, setOf("lumen_module/rows.tsv"), without.toSet()).first().level
        assertEquals(listOf(19, 12), listOf(need(), need("color.label")))
        // one that the module does not ask for, one that a Core of the same level brings anyway, and one that nobody knows
        for (idle in listOf("color.more", "rows.value", "color.labl")) assertTrue(idle in "${assertThrows(IllegalArgumentException::class.java) { need("color.label", idle) }.message}", idle)
    }

    // ------------------------------------------------------------------ who gets a version

    private val images = StoreImage.read(listOf("# model version code core_api recipe core core_code",
        "g0111\t1.0.10-beta34\t34\t7\thost\tno\t3", "g0111\t1.0.10-beta35\t35\t12\thost\tno\t4", "g0111\t1.0.10-beta36\t36\t13\thost\tno\t4", "g0111\t1.0.10-beta37\t37\t15\thost\tnext\t6",
        "g0168\t1.0.10-beta1\t1\t13\thost\tno\t4", "g0082\t1.1.0-beta20\t120\t13\tcore\tyes\t110"))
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

    // ------------------------------------------------------------------ what the button brings beside the modules

    private fun build(code: Int, os: Int, vararg models: String, signer: String = "key of ${models[0]}") = mapOf("version_code" to code, "version_name" to "0.$code", "signer" to signer, "models" to models.toList(), "min_os" to "beta$os", "min_os_code" to os, "core_api" to 13)
    private fun entry(id: String, kind: String, vararg builds: Map<String, Any?>) = mapOf("id" to id, "package" to "org.$id", "kind" to kind, "builds" to builds.toList())
    private fun core(folder: Path, code: Int, vararg models: String): List<CoreBuild> {
        val place = folder.toFile()
        File(place, "changes.json").writeText("{\"core-host\": {\"en\": \"A.\", \"ru\": \"B.\"}}")
        for (model in models) File(place, "$model.apk").writeText("core of $model")
        File(place, "core.tsv").writeText("# a comment\n" + models.joinToString("") { "core-host\torg.core-host\t$code\t0.$code\t17\t$it\tkey of $it\ta.B c.D\t$it.apk\n" })
        return CoreBuild.read(place)
    }
    /** Two models whose images from beta37 and beta28 on can take the Core of today, and what the catalog has. */
    private val cored = StoreImage.read(listOf("g0111\t34\t34\t7\thost\tno\t3", "g0111\t36\t36\t13\thost\tno\t4", "g0111\t37\t37\t16\thost\tyes\t5", "g0111\t38\t38\t17\thost\tnext\t6", "h0061\t27\t27\t13\thost\tno\t4", "h0061\t28\t28\t16\thost\tyes\t5",
        "h0061\t29\t29\t16\thost\tyes\t5", "h0061\t30\t30\t17\thost\tnext\t6", "g0100\t37\t37\t16\thost\tyes\t5"))
    private val live = listOf(entry("night", "module", build(3, 34, "g0111", "h0061", "g0100")), entry("core-host", "core", build(4, 34, "g0111"), build(4, 25, "h0061"), build(4, 34, "g0100")))
    private fun said(entry: Map<String, Any?>) = builds(entry).map { "${it["version_code"]} ${models(it).joinToString(" ")} from ${it["min_os_code"]}" }

    @Test fun `a new Lumen Core is for the chosen models alone, and the one of before stays for the images that cannot take it`(@TempDir folder: Path) {
        val (files, report) = LinkedHashMap<String, File>() to StringBuilder()
        val made = StoreParts.core(live, core(folder, 6, "g0111", "h0061"), cored, files, report)
        assertEquals(listOf("6 g0111 from 37", "6 h0061 from 28", "4 g0111 from 34", "4 h0061 from 25", "4 g0100 from 34"), said(made[1]))
        assertEquals(live[0], made[0])
        assertEquals(builds(live[1]).toSet(), builds(made[1]).drop(2).toSet())
        val new = builds(made[1])[0]
        assertEquals(listOf("version_code", "version_name", "url", "sha256", "size", "signer", "models", "min_os", "min_os_code", "core_api", "permissions", "changes"), new.keys.toList())
        assertEquals(listOf("https://api.lumen-os.net/store/v3/apk/core-host/core-host-6-g0111.apk", 17, listOf("a.B", "c.D"), "key of g0111"), listOf(new["url"], new["core_api"], new["permissions"], new["signer"]))
        assertEquals(listOf("apk/core-host/core-host-6-g0111.apk", "apk/core-host/core-host-6-h0061.apk"), files.keys.toList())
        assertTrue("0.4 stays for g0111 from beta34" in report, "$report")
        // a module that needs it is planned with it
        val cores = builds(made[1]).flatMap { build -> models(build).map { Triple(it, build["min_os_code"] as Int, build["core_api"] as Int) } }
        assertEquals(listOf(37 to true, 28 to true, null), listOf("g0111", "h0061", "g0100").map { model -> StorePlan(cored, cores).first(model, 17)?.let { it.os.code to it.out } })
        assertEquals(38 to false, StorePlan(cored, emptyList()).first("g0111", 17)?.let { it.os.code to it.out })
    }

    @Test fun `a Lumen Core that no projector would take is refused`(@TempDir folder: Path) {
        fun refused(why: String, live: List<Map<String, Any?>> = this.live, images: List<StoreImage> = cored, code: Int = 6) =
            assertTrue(why in "${assertThrows(IllegalArgumentException::class.java) { StoreParts.core(live, core(folder, code, "g0111"), images, LinkedHashMap(), StringBuilder()) }.message}", why)
        refused("g0111 37 has 5 itself", code = 5)
        refused("whose newest image 37 lacks what it needs", images = cored.map { if (it.os.code == 37) it.copy(takes = false) else it })
        refused("no image of g0111 with a Lumen Core is out", images = cored.filter { it.model != "g0111" || !it.out })
        refused("the catalog has version 6 for g0111 already", live = listOf(entry("core-host", "core", build(6, 34, "g0111"))))
        refused("g0111 has another key in the catalog", live = listOf(entry("core-host", "core", build(4, 34, "g0111", signer = "x"))))
        refused("the catalog has no entry core-host", live = live.take(1))
        refused("in the catalog, not the Lumen Core", live = listOf(entry("core-host", "module", build(4, 34, "g0111"))))
    }

    @Test fun `the way back is the newest signed list that does not have the present version`(@TempDir folder: Path) {
        val now = listOf(entry("fan", "module", build(1, 37, "g0111", "h0061")), live[0], entry("core-host", "core", build(6, 37, "g0111"), build(6, 28, "h0061"), build(4, 34, "g0111"), build(4, 25, "h0061"), build(4, 34, "g0100")))
        // The first Store has never got the new Core, so its list is the same in both sets.
        val first = listOf(live[0], entry("core-host", "core", build(4, 34, "g0111"), build(4, 25, "h0061")))
        fun list(serial: Int, modules: List<Map<String, Any?>>) = listOf("v3" to first, "v4" to modules).forEach { (name, all) -> File(folder.toFile(), "$name-$serial.json").writeText(CatalogJson.write(mapOf("format" to 4, "serial" to if (name == "v3") 13 else serial, "modules" to all))) }
        fun lists(ids: List<String>, vararg models: String) = StoreParts.back(mapOf("v4" to now, "v3" to first), ids, models.toSet(), folder.toFile(), StringBuilder())
        fun back(ids: List<String>, vararg models: String) = lists(ids, *models).getValue("v4")
        list(105, listOf(entry("core-host", "core", build(3, 34, "g0111"))))
        list(106, live)
        list(110, now)
        val both = back(listOf("core-host", "fan"), "h0061", "g0111")
        assertEquals(CatalogJson.write(live), CatalogJson.write(both))
        assertEquals(CatalogJson.write(first), CatalogJson.write(lists(listOf("fan", "core-host"), "g0111", "h0061").getValue("v3")))
        // for one projector alone the others keep theirs
        assertEquals(listOf("1 h0061 from 37"), said(back(listOf("fan"), "g0111")[0]))
        assertEquals(listOf("6 h0061 from 28", "4 g0111 from 34", "4 h0061 from 25", "4 g0100 from 34"), said(back(listOf("core-host"), "g0111")[2]))
        fun refused(why: String, vararg ids: String) = assertTrue(why in "${assertThrows(IllegalArgumentException::class.java) { back(ids.toList(), "g0111") }.message}", why)
        refused("other is not in the catalog", "other")
        for (serial in listOf(105, 106)) File(folder.toFile(), "v4-$serial.json").delete()
        refused("every signed list that is there has version 1 already", "fan")
    }

    // ------------------------------------------------------------------ what a module says of itself

    private fun entryOf(edit: (String) -> String) = StoreEntry("x", JsonSlurper().parseText(edit(File(root, "template/module/${StoreEntry.FILE}").readText())) as Map<*, *>)
    private fun refused(why: String, edit: (String) -> String) = assertTrue(why in "${assertThrows(IllegalArgumentException::class.java) { entryOf(edit) }.message}")

    @Test fun `what the Store or its reader would trip over is said before`() {
        assertEquals("system", entryOf { it }.category)
        refused("category") { it.replace("\"system\"", "\"apps\"") }
        refused("icon") { it.replace("\"info\"", "\"In Fo\"") }
        refused("English and Russian") { it.replace("\"ru\"", "\"uk\"") }
        refused("long dash") { it.replace("Says under its row", "Says \u2014 under its row") }
        refused("401") { it.replace("Says under its row which signal the projector shows. Off until you turn it on. It changes nothing.", "a".repeat(401)) }
        refused("nobody reads") { it.replace("\"icon\"", "\"colour\": 1, \"icon\"") }
        refused("core has a level") { it.replace("\"icon\"", "\"core\": {\"level\": 13}, \"icon\"") }
        refused("without says what") { it.replace("\"icon\"", "\"without\": {\"light.dim\": \"\"}, \"icon\"") }
        refused("without is no object") { it.replace("\"icon\"", "\"without\": [\"light.dim\"], \"icon\"") }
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
