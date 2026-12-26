// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/** The table of the planted faults: a row that is read wrongly, or that no longer fits its file, would let a rule go unasked. */
class FaultTest {
    private val table = """
        # a comment
        == src/A.java

        # the rule
        first
        -one
        +
        two pairs, over two lines
        -a
        -b
        +c
        -d
        +e
        == res/values/strings.xml
        taken away
        -text
    """.trimIndent().lines()

    @Test fun theTableIsRead() {
        val all = Fault.read(table)
        assertEquals(listOf("src/A.java" to "first", "src/A.java" to "two pairs, over two lines", "res/values/strings.xml" to "taken away"), all.map { it.file to it.why })
        assertEquals(listOf("one" to "", "a\nb" to "c", "d" to "e", "text" to ""), all.flatMap { it.changes })
    }

    @Test fun everyPairIsPlanted() = assertEquals("x c e", Fault.read(table)[1].plant("x a\nb d"))

    @Test fun aTextThatIsGoneOrStandsTwiceIsRefused() {
        val fault = Fault.read(table)[0]
        assertThrows(IllegalArgumentException::class.java) { fault.plant("two") }
        assertThrows(IllegalArgumentException::class.java) { fault.plant("one one") }
    }
}
