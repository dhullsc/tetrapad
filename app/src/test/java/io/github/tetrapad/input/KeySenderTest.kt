package io.github.tetrapad.input

import org.junit.Assert.assertEquals
import org.junit.Test

class KeySenderTest {
    private var now = 0L
    private val log = mutableListOf<String>()
    private val sender = KeySender({ now }) { down, stroke, downTime, eventTime ->
        log += "${stroke.domCode} ${if (down) "down" else "up"} $downTime $eventTime"
    }

    private fun at(time: Long, act: KeySender.() -> Unit): List<String> {
        now = time
        log.clear()
        sender.act()
        return log.toList()
    }

    private fun binds(vararg codes: Pair<GameAction, String>) = KeyBinds("custom", codes.associate { it.first to KeyTable.fromDomCode(it.second)!! })

    @Test fun `press and release`() {
        assertEquals(listOf("ArrowLeft down 10 10"), at(10) { press(GameAction.MOVE_LEFT) })
        assertEquals(listOf("ArrowLeft up 10 25"), at(25) { release(GameAction.MOVE_LEFT) })
        assertEquals(emptyList<String>(), at(30) { release(GameAction.MOVE_LEFT) })
    }

    @Test fun `pressing a held action presses its key again`() {
        at(10) { press(GameAction.HARD_DROP) }
        assertEquals(listOf("Space up 10 20", "Space down 20 20"), at(20) { press(GameAction.HARD_DROP) })
        assertEquals(listOf("Space up 20 30"), at(30) { release(GameAction.HARD_DROP) })
    }

    @Test fun `an unbound action sends nothing`() {
        sender.binds = binds()
        assertEquals(emptyList<String>(), at(10) { press(GameAction.HOLD); release(GameAction.HOLD); releaseAll() })
    }

    @Test fun `a held key is released even after the binds changed`() {
        at(10) { press(GameAction.HOLD); press(GameAction.RETRY) }
        sender.binds = binds(GameAction.HOLD to "ShiftLeft")
        assertEquals(listOf("KeyC up 10 20", "ShiftLeft down 20 20"), at(20) { press(GameAction.HOLD) })
        assertEquals(listOf("KeyR up 10 30"), at(30) { press(GameAction.RETRY) })
        assertEquals(listOf("ShiftLeft up 20 40"), at(40) { release(GameAction.HOLD); release(GameAction.RETRY) })
    }

    @Test fun `actions sharing a key hold it until the last one lets go`() {
        sender.binds = binds(GameAction.ROTATE_CW to "KeyX", GameAction.ROTATE_180 to "KeyX")
        assertEquals(listOf("KeyX down 10 10"), at(10) { press(GameAction.ROTATE_CW) })
        assertEquals(listOf("KeyX up 10 20", "KeyX down 20 20"), at(20) { press(GameAction.ROTATE_180) })
        assertEquals(listOf("KeyX up 20 30", "KeyX down 30 30"), at(30) { press(GameAction.ROTATE_CW) })
        assertEquals(emptyList<String>(), at(40) { release(GameAction.ROTATE_CW) })
        assertEquals(listOf("KeyX up 30 50"), at(50) { release(GameAction.ROTATE_180) })
    }

    @Test fun `releaseAll lets go of every key once`() {
        sender.binds = binds(GameAction.ROTATE_CW to "KeyX", GameAction.ROTATE_180 to "KeyX", GameAction.HOLD to "KeyC")
        at(10) { press(GameAction.HOLD) }
        at(20) { press(GameAction.ROTATE_CW); press(GameAction.ROTATE_180) }
        assertEquals(listOf("KeyC up 10 30", "KeyX up 20 30"), at(30) { releaseAll() })
        assertEquals("the other action on KeyX is no longer held", listOf("KeyX down 40 40", "KeyX up 40 40"), at(40) { press(GameAction.ROTATE_CW); release(GameAction.ROTATE_CW) })
        assertEquals(emptyList<String>(), at(50) { GameAction.entries.forEach(::release); releaseAll() })
    }
}
