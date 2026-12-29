package io.github.tetrapad.input

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class KeyTableTest {
    /** DOM code, kernel KEY_ name, Android KEYCODE_ name. */
    private val names: List<List<String>> =
        ('A'..'Z').map { listOf("Key$it", "$it", "$it") } +
            ('0'..'9').map { listOf("Digit$it", "$it", "$it") } +
            ('0'..'9').map { listOf("Numpad$it", "KP$it", "NUMPAD_$it") } +
            (1..12).map { listOf("F$it", "F$it", "F$it") } +
            """
            ArrowLeft LEFT DPAD_LEFT
            ArrowRight RIGHT DPAD_RIGHT
            ArrowUp UP DPAD_UP
            ArrowDown DOWN DPAD_DOWN
            Space SPACE SPACE
            Enter ENTER ENTER
            Tab TAB TAB
            Escape ESC ESCAPE
            Backspace BACKSPACE DEL
            Insert INSERT INSERT
            Delete DELETE FORWARD_DEL
            Home HOME MOVE_HOME
            End END MOVE_END
            PageUp PAGEUP PAGE_UP
            PageDown PAGEDOWN PAGE_DOWN
            CapsLock CAPSLOCK CAPS_LOCK
            ControlLeft LEFTCTRL CTRL_LEFT
            ControlRight RIGHTCTRL CTRL_RIGHT
            ShiftLeft LEFTSHIFT SHIFT_LEFT
            ShiftRight RIGHTSHIFT SHIFT_RIGHT
            AltLeft LEFTALT ALT_LEFT
            AltRight RIGHTALT ALT_RIGHT
            MetaLeft LEFTMETA META_LEFT
            MetaRight RIGHTMETA META_RIGHT
            Minus MINUS MINUS
            Equal EQUAL EQUALS
            BracketLeft LEFTBRACE LEFT_BRACKET
            BracketRight RIGHTBRACE RIGHT_BRACKET
            Semicolon SEMICOLON SEMICOLON
            Quote APOSTROPHE APOSTROPHE
            Backquote GRAVE GRAVE
            Backslash BACKSLASH BACKSLASH
            IntlBackslash 102ND BACKSLASH
            Comma COMMA COMMA
            Period DOT PERIOD
            Slash SLASH SLASH
            NumpadEnter KPENTER NUMPAD_ENTER
            NumpadAdd KPPLUS NUMPAD_ADD
            NumpadSubtract KPMINUS NUMPAD_SUBTRACT
            NumpadMultiply KPASTERISK NUMPAD_MULTIPLY
            NumpadDivide KPSLASH NUMPAD_DIVIDE
            NumpadDecimal KPDOT NUMPAD_DOT
            NumpadEqual KPEQUAL NUMPAD_EQUALS
            """.trim().lines().map { it.trim().split(" ") }

    @Test fun `key codes are Android's`() {
        for ((dom, _, android) in names) {
            assertEquals(dom, KeyEvent::class.java.getField("KEYCODE_$android").getInt(null), KeyTable.fromDomCode(dom)?.keyCode)
        }
    }

    @Test fun `scan codes are the kernel's`() {
        val header = File("/usr/include/linux/input-event-codes.h")
        assumeTrue("needs the Linux headers", header.exists())
        val evdev = Regex("""#define KEY_(\w+)\s+(\d+)""").findAll(header.readText()).associate { it.groupValues[1] to it.groupValues[2].toInt() }
        for ((dom, kernel) in names) assertEquals(dom, evdev.getValue(kernel), KeyTable.fromDomCode(dom)?.scanCode)
    }

    @Test fun `labels as TETR IO displays them`() {
        val labels = mapOf(
            "LEFT" to "ArrowLeft", "RIGHT" to "ArrowRight", "UP" to "ArrowUp", "DOWN" to "ArrowDown", "SPACE" to "Space",
            "CTRL" to "ControlLeft", "SHIFT" to "ShiftLeft", "ALT" to "AltLeft", "ESCAPE" to "Escape", "TAB" to "Tab",
            "ENTER" to "Enter", "BACKSPACE" to "Backspace", "NUMPADENTER" to "NumpadEnter",
        ) + ('A'..'Z').associate { "$it" to "Key$it" } + ('0'..'9').associate { "$it" to "Digit$it" } + ('0'..'9').associate { "NUMPAD$it" to "Numpad$it" }
        for ((label, dom) in labels) assertEquals(label, dom, KeyTable.fromLabel(label)?.domCode)
    }

    @Test fun `DOM codes in any case are labels too`() {
        for ((dom) in names) {
            for (label in listOf(dom, dom.uppercase(), dom.lowercase())) assertEquals(label, dom, KeyTable.fromLabel(label)?.domCode)
        }
    }

    @Test fun `modifiers on both sides are modifiers, and nothing else is`() {
        val modifiers = names.map { it[0] }.filter { KeyTable.fromDomCode(it)!!.isModifier }
        assertEquals(listOf("Control", "Shift", "Alt", "Meta").flatMap { listOf("${it}Left", "${it}Right") }, modifiers)
    }

    @Test fun `anything else is no key`() {
        for (label in listOf("[NOT SET]", "", "KEY", "NUMPAD", "F13", "LEFTX")) assertNull(label, KeyTable.fromLabel(label))
        assertNull(KeyTable.fromDomCode("LEFT"))
    }
}
