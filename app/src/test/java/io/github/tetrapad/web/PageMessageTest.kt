package io.github.tetrapad.web

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class PageMessageTest {
    @Test fun `state`() {
        assertEquals(
            PageMessage.State(PageState(playing = true, chat = false, drawer = true, spectating = false, multi = true, menu = "zen", banner = 90)),
            PageMessage.parse("""{"t":"state","playing":true,"chat":false,"drawer":true,"spectating":false,"multi":true,"menu":"zen","banner":90}"""),
        )
    }

    @Test fun `a banner never takes more than a strip`() {
        fun banner(value: String) = (PageMessage.parse("""{"t":"state","banner":$value}""") as PageMessage.State).state.banner
        assertEquals(100, banner("100"))
        assertEquals(200, banner("99999"))
        assertEquals(0, banner("-5"))
        assertEquals(0, banner("null"))
    }

    @Test fun `missing or odd state fields mean not playing`() {
        for (raw in listOf("""{"t":"state"}""", """{"t":"state","playing":1,"chat":[],"menu":null}""", """{"t":"state","playing":{"a":true}}""")) {
            assertFalse(raw, (PageMessage.parse(raw) as PageMessage.State).state.wantsControls)
        }
    }

    @Test fun `binds keep the whole message for the key parser`() {
        val raw = """{"t":"binds","style":"custom","custom":{"moveLeft":["LEFT","NUMPAD4"]}}"""
        assertEquals(PageMessage.Binds("custom", raw), PageMessage.parse(raw))
        assertNull(PageMessage.parse("""{"t":"binds","style":"<b>evil</b>"}"""))
        assertNull(PageMessage.parse("""{"t":"binds"}"""))
        assertNull(PageMessage.parse("""{"t":"binds","style":"custom","custom":{"hold":["${"X".repeat(20_000)}"]}}"""))
    }

    @Test fun `open and ready`() {
        assertEquals(PageMessage.OpenControls, PageMessage.parse("""{"t":"open"}"""))
        assertEquals(PageMessage.Ready(true), PageMessage.parse("""{"t":"ready","entry":true}"""))
        assertEquals(PageMessage.Ready(false), PageMessage.parse("""{"t":"ready","entry":false}"""))
        assertEquals(PageMessage.Ready(false), PageMessage.parse("""{"t":"ready"}"""))
    }

    @Test fun `file`() {
        val file = PageMessage.parse("""{"t":"file","name":"replay.ttr","mime":"application/json","b64":"${encode("{}")}"}""") as PageMessage.File
        assertEquals("replay.ttr", file.name)
        assertEquals("application/json", file.mime)
        assertArrayEquals("{}".toByteArray(), file.bytes)
    }

    @Test fun `a file the page could not read is empty`() {
        assertEquals(0, (PageMessage.parse("""{"t":"file","name":"replay.ttr","mime":"","b64":""}""") as PageMessage.File).bytes.size)
        assertEquals(0, (PageMessage.parse("""{"t":"file"}""") as PageMessage.File).bytes.size)
    }

    @Test fun `files that are broken or too big are dropped`() {
        assertNull(PageMessage.parse("""{"t":"file","name":"a","b64":"not base64!"}"""))
        val limit = Base64.getEncoder().encodeToString(ByteArray(PageMessage.MAX_FILE_BYTES))
        assertEquals(PageMessage.MAX_FILE_BYTES, (PageMessage.parse("""{"t":"file","b64":"$limit"}""") as PageMessage.File).bytes.size)
        val tooBig = Base64.getEncoder().encodeToString(ByteArray(PageMessage.MAX_FILE_BYTES + 3))
        assertNull(PageMessage.parse("""{"t":"file","b64":"$tooBig"}"""))
        assertNull(PageMessage.parse("""{"t":"open","x":"$tooBig$tooBig"}"""))
    }

    @Test fun `anything else is dropped`() {
        for (raw in listOf("", "null", "[]", "42", "\"open\"", "{", "{}", """{"t":"exec","cmd":"x"}""", """{"t":["open"]}""")) {
            assertNull(raw, PageMessage.parse(raw))
        }
        assertNull(PageMessage.parse("{\"t\":" + "[".repeat(2_000_000)))
        assertNull(PageMessage.parse("{\"t\":" + "[".repeat(3_000) + "]".repeat(3_000) + "}"))
    }

    @Test fun `chat and the settings drawer take the controls away`() {
        fun wantsControls(fields: String) = (PageMessage.parse("""{"t":"state","playing":true$fields}""") as PageMessage.State).state.wantsControls
        assertTrue(wantsControls(""))
        assertTrue(wantsControls(""","chat":false,"drawer":false"""))
        assertFalse(wantsControls(""","chat":true"""))
        assertFalse(wantsControls(""","drawer":true"""))
    }

    @Test fun `watching is not playing`() {
        val state = (PageMessage.parse("""{"t":"state","playing":false,"spectating":true}""") as PageMessage.State).state
        assertTrue(state.spectating)
        assertFalse(state.wantsControls)
    }

    private fun encode(text: String) = Base64.getEncoder().encodeToString(text.toByteArray())
}
