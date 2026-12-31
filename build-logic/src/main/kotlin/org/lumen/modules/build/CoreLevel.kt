// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.Handle
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/** A level of Lumen Core and what asks for it. */
internal data class CoreLevel(val level: Int, val why: String)

/**
 * Which Lumen Core a module needs, `min_core` of the catalog: the highest level among the operations that its finished classes name, by the table that
 * Lumen Core has of them (apps/core/lumen-module-api/levels.tsv). An operation is a constant of the protocol, so its name stands in the class as it is.
 *
 * Of the SDK (org.lumen.moduleapi) only what a class of the module calls counts, with everything behind it. What its service does by itself needs no level: it gets along without an
 * answer (the fields of the picture HUD). The operations of [without] need none either: the module says so in store/entry.json.
 */
internal class CoreLevels(table: List<String>, without: Set<String> = emptySet()) {
    private val operations = HashMap<String, Int>()
    /** Operation to the arguments that came later than itself. */
    private val arguments = HashMap<String, Map<String, Int>>()

    init {
        for (line in table) {
            if (line.isBlank() || line.startsWith("#")) continue
            val row = line.split('\t')
            fun number(said: String) = requireNotNull(said.toIntOrNull()) { "levels.tsv: $line" }
            require(row.size >= 2 && operations.put(row[0], number(row[1])) == null) { "levels.tsv: $line" }
            if (row[0] in without) operations.remove(row[0])
            else if (row.size > 2) arguments[row[0]] = row.drop(2).associate { it.substringBefore('=') to number(it.substringAfter('=')) }
        }
    }

    /** What the words of one class ask for. A name that is put together while the module runs ("cec." and the rest) counts as the first level of its capability. */
    fun of(name: String, words: Set<String>): List<CoreLevel> {
        val at = name.substringAfterLast('/')
        val whole = words.mapNotNull { word -> operations[word]?.let { CoreLevel(it, "$word in $at") } }
        val later = arguments.flatMap { (operation, keys) -> if (operation !in words) emptyList() else keys.filter { it.key in words }.map { (key, level) -> CoreLevel(level, "$operation with $key in $at") } }
        val parts = words.filter { it.endsWith(".") }.mapNotNull { word -> operations.filterKeys { it.startsWith(word) }.values.minOrNull()?.let { CoreLevel(it, "$word in $at") } }
        return whole + later + parts
    }

    /** What the classes of [jar] and the files of the package ask for, the highest first. */
    fun of(jar: File?, assets: Set<String>): List<CoreLevel> {
        val all = ArrayList<CoreLevel>()
        if ("lumen_module/rows.tsv" in assets) all += CoreLevel(ROWS, "its rows in the menu")
        if ("lumen_kmod/kmod.rows" in assets) all += CoreLevel(operations.getValue("kmod.load"), "its kernel module")
        val classes = jar?.let(ClassWords::all).orEmpty()
        val (sdk, own) = classes.partition { it.name.startsWith(SDK) }
        val shared = sdk.associateBy { it.name }
        for (one in own) all += of(one.name, one.methods.values.flatMapTo(HashSet(one.words)) { it.words + it.calls.flatMap { call -> behind(call, shared, HashSet()) } })
        return all.distinct().sortedWith(compareBy({ -it.level }, { it.why }))
    }

    /** The words behind a call into the SDK: CorePort.note(...) asks for settings.put. */
    private fun behind(call: Call, shared: Map<String, ClassWords>, seen: MutableSet<Call>): Set<String> {
        if (!seen.add(call)) return emptySet()
        val of = shared[call.owner] ?: return emptySet()
        // a method that the class has from the interface or the class above it
        val method = of.methods[call.method] ?: return of.above.flatMapTo(HashSet()) { behind(Call(it, call.method), shared, seen) }
        return method.words + method.calls.flatMap { behind(it, shared, seen) }
    }

    companion object {
        /** What [jar] and [assets] ask for by [table], without the operations that the module gets along [without]. One of those that asks for no newer Core than the rest is refused. */
        fun asked(table: List<String>, jar: File?, assets: Set<String>, without: Set<String>): List<CoreLevel> {
            val asked = CoreLevels(table, without).of(jar, assets)
            val need = asked.firstOrNull()?.level ?: 1
            for (one in without) require((CoreLevels(table, without - one).of(jar, assets).firstOrNull()?.level ?: 1) > need) { "the module needs Core $need with $one and without it. Take it out of \"without\"" }
            return asked
        }

        /** The rows of a module are in the menu since this level. */
        private const val ROWS = 4
        private const val SDK = "org/lumen/moduleapi/"
    }
}

/** A method by its class, its name and what it takes. */
internal data class Call(val owner: String, val method: String)

/** The text constants of one class, by method, and the methods that each of them calls. */
internal class ClassWords(code: ByteArray) {
    class Method(val words: MutableSet<String> = HashSet(), val calls: MutableSet<Call> = HashSet())

    var name = ""
        private set
    /** The class above it and its interfaces. */
    var above = emptyList<String>()
        private set
    /** The constants that are fields. */
    val words = HashSet<String>()
    val methods = HashMap<String, Method>()

    init {
        ClassReader(code).accept(object : ClassVisitor(Opcodes.ASM9) {
            override fun visit(version: Int, access: Int, name: String, signature: String?, superName: String?, interfaces: Array<out String>?) {
                this@ClassWords.name = name
                above = listOfNotNull(superName) + interfaces.orEmpty()
            }

            override fun visitField(access: Int, name: String, descriptor: String, signature: String?, value: Any?): FieldVisitor? {
                if (value is String) words += value
                return null
            }

            override fun visitMethod(access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<out String>?): MethodVisitor {
                val method = Method().also { methods[name + descriptor] = it }
                return object : MethodVisitor(Opcodes.ASM9) {
                    override fun visitLdcInsn(value: Any?) {
                        if (value is String) method.words += value
                    }

                    override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) {
                        method.calls += Call(owner, name + descriptor)
                    }

                    // a lambda or a method reference
                    override fun visitInvokeDynamicInsn(name: String, descriptor: String, bootstrap: Handle, vararg arguments: Any) {
                        for (one in arguments) if (one is Handle) method.calls += Call(one.owner, one.name + one.desc)
                    }
                }
            }
        }, ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES)
    }

    companion object {
        /** Those of every class in [jar]. */
        fun all(jar: File): List<ClassWords> = ZipFile(jar).use { zip -> zip.entries().asSequence().filter { it.name.endsWith(".class") }.map { ClassWords(zip.getInputStream(it).readBytes()) }.toList() }
    }
}

/** Writes build/modules/ID/core-level.tsv: the level that the module needs, and below it everything that asks for one. */
@DisableCachingByDefault(because = "it takes less time than a look into the cache")
abstract class CoreLevelTask : DefaultTask() {
    @get:Internal abstract val root: Property<File>
    @get:Internal abstract val lumenOs: Property<File>
    @get:Internal abstract val moduleDir: Property<File>
    @get:Internal abstract val moduleName: Property<String>

    init { outputs.upToDateWhen { false } }

    @TaskAction
    fun work() {
        val work = File(root.get(), "build/modules/${moduleName.get()}")
        val assets = File(work, "tree/assets").let { dir -> dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).invariantSeparatorsPath }.toSet() }
        val entry = StoreEntry.of(moduleDir.get())
        val asked = try {
            CoreLevels.asked(File(lumenOs.get(), LEVELS).readLines(), File(work, "apk/classes.jar").takeIf { it.isFile }, assets, entry?.without.orEmpty())
        } catch (e: IllegalArgumentException) {
            throw GradleException("${moduleName.get()}, store/entry.json: ${e.message}", e)
        }
        val declared = entry?.core
        val need = asked.firstOrNull()?.level ?: 1
        if (declared != null && declared.level <= need) throw GradleException("${moduleName.get()}: store/entry.json asks for Core ${declared.level} (${declared.why}), " +
            "and the module needs $need already: ${asked.first().why}. Take \"core\" out of it")
        val all = (listOfNotNull(declared) + asked).ifEmpty { listOf(CoreLevel(1, "nothing that is newer")) }
        File(work, FILE).writeText(all.joinToString("") { "${it.level}\t${it.why}\n" })
        logger.info("${moduleName.get()} needs Lumen Core ${all.first().level}: ${all.first().why}")
    }

    companion object {
        const val FILE = "core-level.tsv"
        const val LEVELS = "apps/core/lumen-module-api/levels.tsv"

        /** The level that the module of [id] needs, after its task has run. */
        internal fun read(root: File, id: String): CoreLevel = File(root, "build/modules/$id/$FILE").readLines().first().split('\t').let { CoreLevel(it[0].toInt(), it[1]) }
    }
}
