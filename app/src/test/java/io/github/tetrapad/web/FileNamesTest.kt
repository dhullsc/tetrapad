package io.github.tetrapad.web

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class FileNamesTest {
    @Test fun `ordinary names pass through`() {
        for (name in listOf("replay.ttr", "40L 27.123s (PB).ttrm", "リプレイ.ttr", "a.tar.gz", "noextension")) assertEquals(name, clean(name))
    }

    @Test fun `paths are reduced to the file`() {
        assertEquals("x.ttr", clean("../../data/x.ttr"))
        assertEquals("x.ttr", clean("C:\\Users\\me\\x.ttr"))
        assertEquals("prefs.xml", clean("/data/data/io.github.tetrapad/shared_prefs/prefs.xml"))
    }

    @Test fun `names that hide something are cleaned`() {
        assertEquals("replayrtt.apk", clean("replay\u202Ertt.apk"))
        assertEquals("ab.ttr", clean("a\u0000\nb.ttr"))
        assertEquals("hidden.ttr", clean(" ..hidden.ttr. "))
        assertEquals("abc.ttr", clean("a<b>:\"|?*c.ttr"))
    }

    @Test fun `nothing usable gives the fallback`() {
        for (name in listOf("", " ", "..", "/", "a/", "\u202E", "???")) assertEquals("[$name]", FALLBACK, clean(name))
    }

    @Test fun `long names keep their extension`() {
        val name = clean("x".repeat(500) + ".ttrm")
        assertEquals("x".repeat(75) + ".ttrm", name)
        assertEquals("x".repeat(80), clean("x".repeat(81)))
        assertEquals(80, clean("x." + "y".repeat(100)).length)
        assertEquals("\uD83D\uDE00".repeat(37) + ".ttrm", clean("\uD83D\uDE00".repeat(100) + ".ttrm")) // not half an emoji before the dot
    }

    @Test fun `picker types`() {
        assertArrayEquals(arrayOf("image/png", "image/jpeg"), types("image/png", "image/jpeg", "image/png"))
        assertArrayEquals(arrayOf("image/png", "application/json"), types(".PNG, .json"))
        assertArrayEquals(arrayOf("image/*"), types("image/*"))
    }

    @Test fun `extensions Android does not know mean any file`() {
        for (accept in listOf(".ttr", ".ttc", ".ttr,.ttrm", "image/png,.ttc", "", "ttr", ".")) assertArrayEquals(accept, arrayOf("*/*"), types(accept))
        assertArrayEquals(arrayOf("*/*"), types())
    }

    private fun clean(name: String) = FileNames.sanitize(name, FALLBACK)
    private fun types(vararg accept: String) =
        FileNames.pickerTypes(accept.toList()) { mapOf("png" to "image/png", "json" to "application/json")[it] }

    private companion object { const val FALLBACK = "tetrio.json" }
}
