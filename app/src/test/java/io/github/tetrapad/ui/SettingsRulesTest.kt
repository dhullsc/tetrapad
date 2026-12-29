package io.github.tetrapad.ui

import io.github.tetrapad.input.GameAction
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VkTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRulesTest {
    private fun VkTuning.weights() = touchWeight to currentWeight

    @Test fun theWeightSlidersPushEachOther() {
        val tuning = VkTuning(touchWeight = .3f, currentWeight = .4f)
        tuning.slideTouch(.2f); assertEquals(.2f to .4f, tuning.weights())
        tuning.slideTouch(.7f); assertEquals(.7f to .7f, tuning.weights())
        tuning.slideCurrent(.9f); assertEquals(.7f to .9f, tuning.weights())
        tuning.slideCurrent(.1f); assertEquals(.1f to .1f, tuning.weights())
        tuning.slideTouch(1f); assertEquals(1f to 1f, tuning.weights())
        tuning.slideCurrent(0f); assertEquals(0f to 0f, tuning.weights())
    }

    @Test fun missingMovesAreNamed() {
        val config = ControlsConfig()
        assertEquals(emptyList<String>(), config.missingMoves())
        config.org[4].ava = false
        config.org[7].ava = false
        config.org[8].ava = false
        assertEquals(listOf("Rotate 180", "Hold"), config.missingMoves())
    }

    @Test fun aFunctionKeyShowsOnlyWithAJob() {
        val config = ControlsConfig()
        assertTrue(config.shows(1))
        assertFalse(config.shows(9))
        config.org[8].ava = false
        config.assign(9, GameAction.CHAT)
        assertEquals(GameAction.CHAT, config.func1)
        assertTrue(config.shows(9))
        config.assign(10, GameAction.EXIT)
        assertEquals("Forfeit", config.keyName(10))
        config.assign(9, null)
        assertFalse(config.shows(9))
    }

    @Test fun everyFunctionHasItsOwnName() {
        val names = ControlsCodec.FUNCTIONS.map(::functionName)
        assertEquals(listOf("Off", "Retry", "Forfeit", "Chat", "Target 1", "Target 2", "Target 3", "Target 4"), names)
    }

    @Test fun resetKeepsTheObjectsOthersHoldOnTo() {
        val config = ControlsConfig(
            skin = 3, icon = false, alpha = 1f, sfx = 1f, vib = 6, spread = 1f, uiScale = 1.4f,
            func1 = GameAction.RETRY, func2 = GameAction.CHAT, tuning = VkTuning(true, true, .8f, .9f),
        )
        val key = config.org[0]
        val tuning = config.tuning
        key.ava = false; key.x = 5f; key.y = 6f; key.r = 7f
        config.reset()
        assertSame(key, config.org[0])
        assertSame(tuning, config.tuning)
        assertEquals(ControlsCodec.encode(ControlsConfig()), ControlsCodec.encode(config))
    }
}
