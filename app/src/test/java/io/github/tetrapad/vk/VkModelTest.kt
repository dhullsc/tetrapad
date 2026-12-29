package io.github.tetrapad.vk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What [VkModel] adds to Techmino, and the calls the view relies on. Everything ported is covered by [VkParityTest]. */
class VkModelTest {
    private val log = mutableListOf<String>()
    private val tuning = VkTuning()
    private val model = VkModel(ControlsConfig.defaultLayout(), tuning, object : VkModel.Sink {
        override fun pressKey(id: Int) { log += "+$id" }
        override fun releaseKey(id: Int) { log += "-$id" }
    })
    private val left = model.keys[0]

    @Test fun `nothing can be hit before the first restore`() {
        assertEquals(0, model.touchDown(80f, 520f))
        model.restore()
        assertEquals(1, model.touchDown(80f, 520f))
        assertEquals(0, model.touchDown(640f, 360f))
        assertEquals(listOf("+1"), log)
    }

    @Test fun `unavailable keys are not hit`() {
        model.restore(available = { it != 1 })
        assertEquals(0, model.touchDown(80f, 520f))
        assertEquals(2, model.touchDown(320f, 520f))
    }

    @Test fun `a second finger presses a held key again, and it is released once`() {
        model.restore()
        model.touchDown(80f, 520f)
        model.touchDown(100f, 520f)
        model.touchUp(80f, 520f)
        model.touchUp(100f, 520f)
        assertEquals(listOf("+1", "+1", "-1"), log)
    }

    @Test fun `a finger that left its key unnoticed does not leave it stuck`() {
        model.restore()
        model.touchDown(80f, 520f)
        model.touchDown(320f, 520f)
        model.touchUp(640f, 360f)
        assertEquals(listOf("+1", "+2"), log)
        model.touchMove(floatArrayOf(320f, 520f, 80f, 520f), count = 1)
        assertEquals(listOf("+1", "+2", "-1"), log)
        model.touchMove(floatArrayOf(), count = 0)
        assertEquals(listOf("+1", "+2", "-1", "-2"), log)
    }

    @Test fun `releaseAll and restore let go of held keys, once`() {
        model.restore()
        model.touchDown(80f, 520f)
        model.touchDown(1200f, 280f)
        model.releaseAll()
        model.releaseAll()
        assertEquals(listOf("+1", "+10", "-1", "-10"), log)
        log.clear()
        model.touchDown(80f, 520f)
        model.restore()
        assertEquals(listOf("+1", "-1"), log)
        assertFalse(left.isDown)
        assertEquals(0f, left.pressTime)
    }

    @Test fun `shifted keys are hit, and drawn back, at their shifted place`() {
        model.restore(shiftX = { if (it < VkSpace.W / 2) -100f else 100f })
        assertEquals(-20f, left.x)
        assertEquals(1300f, model.keys[2].x)
        tuning.track = true
        assertEquals(1, model.touchDown(-10f, 520f))
        assertEquals(-10f * .3f + -20f * .6f + -20f * .1f, left.x, 1e-4f)
    }

    @Test fun `keys above the top limit rest just below it, the others stay`() {
        model.restore(top = 250f)
        assertEquals(330f, model.keys[8].y)  // 280 - 80 is above it
        assertEquals(400f, model.keys[4].y)  // 400 - 80 is not
        assertEquals(9, model.touchDown(80f, 405f))
        tuning.track = true
        model.touchDown(80f, 340f)
        assertEquals(340f * .3f + 330f * .6f + 330f * .1f, model.keys[8].y, 1e-3f)
        model.restore()
        assertEquals(280f, model.keys[8].y)
    }

    @Test fun `update asks for redraws until the ripple has gone`() {
        model.restore()
        assertFalse(model.update(1 / 60f))
        model.touchDown(80f, 520f)
        assertTrue(model.update(1 / 60f))
        assertEquals(9f, left.pressTime, 1e-4f)
        assertTrue("the last frame of the ripple still has to be cleared", model.update(1f))
        assertEquals(0f, left.pressTime)
        assertFalse(model.update(1f))
    }
}
