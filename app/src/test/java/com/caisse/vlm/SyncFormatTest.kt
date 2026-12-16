package com.caisse.vlm

import com.caisse.vlm.data.SyncConfig
import com.caisse.vlm.sync.SyncEngine
import com.caisse.vlm.ui.components.formatAriary
import com.caisse.vlm.ui.components.parseAriary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncFormatTest {
    @Test
    fun connectionCodeRoundTrip() {
        val c = SyncConfig("https://script.google.com/macros/s/abc/exec", "k&y=1")
        assertEquals(c, SyncConfig.fromConnectionCode("Scan: " + c.toConnectionCode()))
        assertNull(SyncConfig.fromConnectionCode("budgetfoyer://connect?url=https%3A%2F%2Fx&key=k"))
        assertNull(SyncConfig.fromConnectionCode("caissevlm://connect?url=http%3A%2F%2Fx&key=k"))
    }

    @Test
    fun sheetAmounts() {
        assertEquals(4_115_400L, SyncEngine.toAriary(4115400))
        assertEquals(4_115_400L, SyncEngine.toAriary("4 115 400"))
        assertEquals(1_500L, SyncEngine.toAriary(1499.6))
        assertNull(SyncEngine.toAriary(""))
        assertNull(SyncEngine.toAriary("abc"))
    }

    @Test
    fun formatting() {
        assertEquals("4 115 400 Ar", formatAriary(4_115_400))
        assertEquals("+500 Ar", formatAriary(500, signed = true))
        assertEquals("−1 000 Ar", formatAriary(-1_000, signed = true))
        assertEquals(1_250_000L, parseAriary("1 250 000"))
        assertNull(parseAriary(""))
    }
}
