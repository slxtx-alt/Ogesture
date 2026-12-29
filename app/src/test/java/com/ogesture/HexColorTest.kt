package com.ogesture

import com.ogesture.data.formatHexColor
import com.ogesture.data.parseHexColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HexColorTest {
    @Test fun parsesWithAndWithoutHash() {
        assertEquals(0xFF4C8DF6.toInt(), parseHexColor("4C8DF6"))
        assertEquals(0xFF4C8DF6.toInt(), parseHexColor(" #4c8df6 "))
    }

    @Test fun rejectsAnythingElse() {
        for (bad in listOf("", "#", "FFF", "4C8DF", "4C8DF61", "GGGGGG", "-12345")) {
            assertNull(bad, parseHexColor(bad))
        }
    }

    @Test fun formattingKeepsLeadingZeros() {
        assertEquals("00000A", formatHexColor(0xFF00000A.toInt()))
        assertEquals(0xFF00000A.toInt(), parseHexColor(formatHexColor(0xFF00000A.toInt())))
    }
}
