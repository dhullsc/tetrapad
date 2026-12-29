package io.github.tetrapad.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class KeyBindsTest {
    private val common = "retry=KeyR exit=Escape chat=KeyT target1=Digit1 target2=Digit2 target3=Digit3 target4=Digit4"

    /** "moveLeft=ArrowLeft ..." for every action that has a key. */
    private fun KeyBinds.describe() =
        GameAction.entries.mapNotNull { action -> this[action]?.let { "${action.bind}=${it.domCode}" } }.joinToString(" ")

    private fun custom(binds: String) = KeyBinds.parse("""{"t":"binds","style":"custom","custom":$binds}""")

    @Test fun `guideline is the default`() {
        val guideline = "moveLeft=ArrowLeft moveRight=ArrowRight rotateCW=KeyX rotateCCW=KeyZ rotate180=KeyA hardDrop=Space softDrop=ArrowDown hold=KeyC $common"
        assertEquals("guideline", KeyBinds.DEFAULT.style)
        assertEquals(guideline, KeyBinds.DEFAULT.describe())
        assertSame(KeyBinds.DEFAULT, KeyBinds.parse("""{"t":"binds","style":"guideline","custom":{"hold":["Q"]}}"""))
    }

    @Test fun wasd() {
        val binds = KeyBinds.parse("""{"t":"binds","style":"wasd","custom":{}}""")
        assertEquals("wasd", binds.style)
        assertEquals("moveLeft=KeyA moveRight=KeyD rotateCW=ArrowRight rotateCCW=ArrowLeft rotate180=ArrowUp hardDrop=KeyS softDrop=KeyW hold=ShiftLeft $common", binds.describe())
    }

    @Test fun `custom takes the first usable label of each action and leaves the rest unbound`() {
        val binds = custom("""{"moveLeft":["LEFT","NUMPAD4"],"moveRight":["[NOT SET]","???","J"],"hold":["[NOT SET]"],"retry":[],"menuUp":["UP"]}""")
        assertEquals("custom", binds.style)
        assertEquals("moveLeft=ArrowLeft moveRight=KeyJ", binds.describe())
        assertEquals("", custom("{}").describe())
    }

    @Test fun `custom uses a modifier only when there is nothing else`() {
        assertEquals("rotateCCW=KeyZ hold=ShiftLeft", custom("""{"rotateCCW":["CTRL","ALTRIGHT","Z","Q"],"hold":["SHIFT","CTRL"]}""").describe())
    }

    @Test fun `malformed messages give the default`() {
        val messages = listOf(
            "", "binds", "null", "[]", "{", "{}", """{"style":null}""", """{"style":7}""", """{"style":"vim"}""",
            """{"style":"custom"}""", """{"style":"custom","custom":["LEFT"]}""",
        )
        for (json in messages) assertSame(json, KeyBinds.DEFAULT, KeyBinds.parse(json))
        assertEquals("a bad entry only costs that action", "hold=KeyC", custom("""{"moveLeft":"LEFT","moveRight":[null,{}],"hold":["C"]}""").describe())
    }
}
