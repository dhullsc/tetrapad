package io.github.tetrapad.input

import android.view.KeyEvent
import org.json.JSONException
import org.json.JSONObject
import java.util.EnumMap

/** One physical key as the page (DOM `KeyboardEvent.code`), Android (`KEYCODE_*`) and Linux (evdev scan code) name it. */
data class KeyStroke(val domCode: String, val keyCode: Int, val scanCode: Int) {
    val isModifier: Boolean
        get() = when (keyCode) {
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> true
            else -> false
        }
}

/** Every key someone could plausibly bind. Scan codes are those of linux/input-event-codes.h, which Chromium turns into `event.code`. */
object KeyTable {
    private val strokes: List<KeyStroke> = buildList {
        fun key(domCode: String, keyCode: Int, scanCode: Int) = add(KeyStroke(domCode, keyCode, scanCode))

        /** Scan codes run along a keyboard row, Android's key codes along the alphabet. */
        fun row(prefix: String, keys: String, firstScanCode: Int, base: Char, baseKeyCode: Int) =
            keys.forEachIndexed { i, c -> key(prefix + c, baseKeyCode + (c - base), firstScanCode + i) }

        row("Digit", "1234567890", 2, '0', KeyEvent.KEYCODE_0)
        row("Key", "QWERTYUIOP", 16, 'A', KeyEvent.KEYCODE_A)
        row("Key", "ASDFGHJKL", 30, 'A', KeyEvent.KEYCODE_A)
        row("Key", "ZXCVBNM", 44, 'A', KeyEvent.KEYCODE_A)
        row("Numpad", "789", 71, '0', KeyEvent.KEYCODE_NUMPAD_0)
        row("Numpad", "456", 75, '0', KeyEvent.KEYCODE_NUMPAD_0)
        row("Numpad", "1230", 79, '0', KeyEvent.KEYCODE_NUMPAD_0)
        for (n in 1..10) key("F$n", KeyEvent.KEYCODE_F1 + n - 1, 58 + n)
        key("F11", KeyEvent.KEYCODE_F11, 87)
        key("F12", KeyEvent.KEYCODE_F12, 88)

        key("ArrowUp", KeyEvent.KEYCODE_DPAD_UP, 103)
        key("ArrowLeft", KeyEvent.KEYCODE_DPAD_LEFT, 105)
        key("ArrowRight", KeyEvent.KEYCODE_DPAD_RIGHT, 106)
        key("ArrowDown", KeyEvent.KEYCODE_DPAD_DOWN, 108)

        key("ControlLeft", KeyEvent.KEYCODE_CTRL_LEFT, 29)
        key("ControlRight", KeyEvent.KEYCODE_CTRL_RIGHT, 97)
        key("ShiftLeft", KeyEvent.KEYCODE_SHIFT_LEFT, 42)
        key("ShiftRight", KeyEvent.KEYCODE_SHIFT_RIGHT, 54)
        key("AltLeft", KeyEvent.KEYCODE_ALT_LEFT, 56)
        key("AltRight", KeyEvent.KEYCODE_ALT_RIGHT, 100)
        key("MetaLeft", KeyEvent.KEYCODE_META_LEFT, 125)
        key("MetaRight", KeyEvent.KEYCODE_META_RIGHT, 126)
        key("CapsLock", KeyEvent.KEYCODE_CAPS_LOCK, 58)

        key("Escape", KeyEvent.KEYCODE_ESCAPE, 1)
        key("Backspace", KeyEvent.KEYCODE_DEL, 14)
        key("Tab", KeyEvent.KEYCODE_TAB, 15)
        key("Enter", KeyEvent.KEYCODE_ENTER, 28)
        key("Space", KeyEvent.KEYCODE_SPACE, 57)
        key("Home", KeyEvent.KEYCODE_MOVE_HOME, 102)
        key("PageUp", KeyEvent.KEYCODE_PAGE_UP, 104)
        key("End", KeyEvent.KEYCODE_MOVE_END, 107)
        key("PageDown", KeyEvent.KEYCODE_PAGE_DOWN, 109)
        key("Insert", KeyEvent.KEYCODE_INSERT, 110)
        key("Delete", KeyEvent.KEYCODE_FORWARD_DEL, 111)

        key("Minus", KeyEvent.KEYCODE_MINUS, 12)
        key("Equal", KeyEvent.KEYCODE_EQUALS, 13)
        key("BracketLeft", KeyEvent.KEYCODE_LEFT_BRACKET, 26)
        key("BracketRight", KeyEvent.KEYCODE_RIGHT_BRACKET, 27)
        key("Semicolon", KeyEvent.KEYCODE_SEMICOLON, 39)
        key("Quote", KeyEvent.KEYCODE_APOSTROPHE, 40)
        key("Backquote", KeyEvent.KEYCODE_GRAVE, 41)
        key("Backslash", KeyEvent.KEYCODE_BACKSLASH, 43)
        key("Comma", KeyEvent.KEYCODE_COMMA, 51)
        key("Period", KeyEvent.KEYCODE_PERIOD, 52)
        key("Slash", KeyEvent.KEYCODE_SLASH, 53)
        key("IntlBackslash", KeyEvent.KEYCODE_BACKSLASH, 86)

        key("NumpadMultiply", KeyEvent.KEYCODE_NUMPAD_MULTIPLY, 55)
        key("NumpadSubtract", KeyEvent.KEYCODE_NUMPAD_SUBTRACT, 74)
        key("NumpadAdd", KeyEvent.KEYCODE_NUMPAD_ADD, 78)
        key("NumpadDecimal", KeyEvent.KEYCODE_NUMPAD_DOT, 83)
        key("NumpadEnter", KeyEvent.KEYCODE_NUMPAD_ENTER, 96)
        key("NumpadDivide", KeyEvent.KEYCODE_NUMPAD_DIVIDE, 98)
        key("NumpadEqual", KeyEvent.KEYCODE_NUMPAD_EQUALS, 117)
    }

    private val byDomCode = strokes.associateBy { it.domCode }

    private val byLabel: Map<String, KeyStroke> = buildMap {
        val prefix = Regex("^(Key|Digit|Arrow)")
        for (stroke in strokes) {
            put(stroke.domCode.uppercase(), stroke)
            put(stroke.domCode.replace(prefix, "").uppercase(), stroke)
        }
        put("CTRL", byDomCode.getValue("ControlLeft"))
        put("SHIFT", byDomCode.getValue("ShiftLeft"))
        put("ALT", byDomCode.getValue("AltLeft"))
    }

    fun fromDomCode(code: String): KeyStroke? = byDomCode[code]

    /** Accepts the names TETR.IO displays ("LEFT", "X", "CTRL", "NUMPAD4") and DOM codes in any case. Null if there is no such key. */
    fun fromLabel(label: String): KeyStroke? = byLabel[label.trim().uppercase()]
}

/** The one key each action is pressed with, under the key scheme chosen in TETR.IO. */
class KeyBinds(val style: String, private val map: Map<GameAction, KeyStroke>) {
    operator fun get(action: GameAction): KeyStroke? = map[action]

    companion object {
        private val COMMON = mapOf(
            GameAction.RETRY to "KeyR", GameAction.EXIT to "Escape", GameAction.CHAT to "KeyT",
            GameAction.TARGET_1 to "Digit1", GameAction.TARGET_2 to "Digit2", GameAction.TARGET_3 to "Digit3", GameAction.TARGET_4 to "Digit4",
        )

        val DEFAULT = scheme(
            "guideline",
            GameAction.MOVE_LEFT to "ArrowLeft", GameAction.MOVE_RIGHT to "ArrowRight",
            GameAction.SOFT_DROP to "ArrowDown", GameAction.HARD_DROP to "Space",
            GameAction.ROTATE_CW to "KeyX", GameAction.ROTATE_CCW to "KeyZ", GameAction.ROTATE_180 to "KeyA",
            GameAction.HOLD to "KeyC",
        )

        private val WASD = scheme(
            "wasd",
            GameAction.MOVE_LEFT to "KeyA", GameAction.MOVE_RIGHT to "KeyD",
            GameAction.SOFT_DROP to "KeyW", GameAction.HARD_DROP to "KeyS",
            GameAction.ROTATE_CW to "ArrowRight", GameAction.ROTATE_CCW to "ArrowLeft", GameAction.ROTATE_180 to "ArrowUp",
            GameAction.HOLD to "ShiftLeft",
        )

        private fun scheme(style: String, vararg codes: Pair<GameAction, String>) =
            KeyBinds(style, (COMMON + codes).mapValues { checkNotNull(KeyTable.fromDomCode(it.value)) })

        /** Reads the page's "binds" message. Anything malformed gives [DEFAULT]. */
        fun parse(json: String): KeyBinds = try {
            val message = JSONObject(json)
            when (message.getString("style")) {
                "wasd" -> WASD
                "custom" -> KeyBinds("custom", customBinds(message.getJSONObject("custom")))
                else -> DEFAULT
            }
        } catch (_: JSONException) {
            DEFAULT
        } catch (_: StackOverflowError) { // Android's org.json recurses into nested input without a limit
            DEFAULT
        }

        /** An action can have several keys. Modifiers come last: held down, they could turn other presses into browser shortcuts. */
        private fun customBinds(custom: JSONObject): Map<GameAction, KeyStroke> = buildMap {
            for (action in GameAction.entries) {
                val labels = custom.optJSONArray(action.bind) ?: continue
                val usable = (0 until labels.length()).mapNotNull { KeyTable.fromLabel(labels.optString(it)) }
                val stroke = usable.firstOrNull { !it.isModifier } ?: usable.firstOrNull() ?: continue
                put(action, stroke)
            }
        }
    }
}

/** Turns button presses into key events. A held button is a held key: TETR.IO does its own repeating. */
class KeySender(private val clock: () -> Long, private val out: Out) {
    fun interface Out { fun key(down: Boolean, stroke: KeyStroke, downTime: Long, eventTime: Long) }

    var binds: KeyBinds = KeyBinds.DEFAULT

    /** What each held action was pressed with, which is what must be released even if [binds] has changed since. */
    private val held = EnumMap<GameAction, KeyStroke>(GameAction::class.java)
    private val downTimes = LinkedHashMap<KeyStroke, Long>()

    /** Pressing an action that is already held lets go of its key and presses it again. */
    fun press(action: GameAction) {
        release(action)
        val stroke = binds[action] ?: return
        up(stroke) // it is still down if another action shares the key
        held[action] = stroke
        val now = clock()
        downTimes[stroke] = now
        out.key(true, stroke, now, now)
    }

    fun release(action: GameAction) {
        val stroke = held.remove(action) ?: return
        if (stroke !in held.values) up(stroke)
    }

    fun releaseAll() {
        held.clear()
        downTimes.keys.toList().forEach(::up)
    }

    private fun up(stroke: KeyStroke) {
        val downTime = downTimes.remove(stroke) ?: return
        out.key(false, stroke, downTime, clock())
    }
}
