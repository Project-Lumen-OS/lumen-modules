// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.util.jar.JarFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

/**
 * The few framework methods outside the public SDK that the shared Lumen libraries call (build-logic/hidden-api.txt,
 * reviewed by the owner), as a jar of android.jar's classes with those methods added as stubs, or of a class with only
 * them where the SDK has none. javac reads it before android.jar; the APK never contains it (the projector's framework
 * has the real methods). A module's own code uses the public SDK only.
 */
object HiddenApi {
    /** rows "CLASS METHOD DESCRIPTOR [static]" of the list; '#' starts a comment */
    fun rows(list: File): List<List<String>> =
        list.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.map { it.split(Regex("\\s+")) }

    fun jar(androidJar: File, list: File, out: File): File {
        if (out.isFile && out.lastModified() >= list.lastModified() && out.lastModified() >= androidJar.lastModified()) return out
        val byClass = rows(list).groupBy { it[0] }
        out.parentFile.mkdirs()
        val tmp = File(out.path + ".tmp")
        JarFile(androidJar).use { jar ->
            ZipOutputStream(tmp.outputStream().buffered()).use { z ->
                for ((cls, methods) in byClass.toSortedMap()) {
                    val e = jar.getEntry("$cls.class")
                    val r = ClassReader(if (e != null) jar.getInputStream(e).readBytes() else ClassWriter(0).run {
                        visit(Opcodes.V17, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, cls, null, "java/lang/Object", null)
                        visitEnd()
                        toByteArray()
                    })
                    val w = ClassWriter(0)
                    r.accept(object : ClassVisitor(Opcodes.ASM9, w) {
                        override fun visitEnd() {
                            for (m in methods) {
                                val static = m.getOrNull(3) == "static"
                                val mv = cv.visitMethod(Opcodes.ACC_PUBLIC or (if (static) Opcodes.ACC_STATIC else 0), m[1], m[2], null, null)
                                mv.visitCode()
                                mv.visitTypeInsn(Opcodes.NEW, "java/lang/RuntimeException")
                                mv.visitInsn(Opcodes.DUP)
                                mv.visitLdcInsn("Stub!")
                                mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/RuntimeException", "<init>", "(Ljava/lang/String;)V", false)
                                mv.visitInsn(Opcodes.ATHROW)
                                val args = org.objectweb.asm.Type.getArgumentsAndReturnSizes(m[2]) shr 2
                                mv.visitMaxs(3, if (static) args - 1 else args)
                                mv.visitEnd()
                            }
                            super.visitEnd()
                        }
                    }, 0)
                    z.putNextEntry(ZipEntry("$cls.class"))
                    z.write(w.toByteArray())
                    z.closeEntry()
                }
            }
        }
        if (!tmp.renameTo(out)) throw IllegalStateException("cannot write $out")
        return out
    }
}
