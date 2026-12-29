package io.github.tetrapad.ui

import io.github.tetrapad.input.GameAction
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VkSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutModelTest {
    private val config = ControlsConfig()
    /** A 20:9 phone: 160 spare units left and right of the box. */
    private val space = VkSpace().apply { resize(2400, 1080) }
    private val model = LayoutModel(config, space)
    private val left = config.org[0]

    private fun move(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        model.grab(fromX, fromY)
        model.drag(toX, toY)
        model.drop()
    }

    @Test fun theNearestKeyUnderTheFingerIsPicked() {
        assertEquals(1, model.keyAt(80f, 520f))
        assertEquals(1, model.keyAt(159f, 520f))
        assertEquals(0, model.keyAt(160f, 520f))
        config.org[1].x = 180f // overlaps key 1, whose centre is at 80
        assertEquals(1, model.keyAt(129f, 520f))
        assertEquals(2, model.keyAt(131f, 520f))
        config.org[1].ava = false
        assertEquals(1, model.keyAt(131f, 520f))
    }

    @Test fun aFunctionKeyWithoutAJobIsNotThere() {
        assertEquals(0, model.keyAt(80f, 280f))
        config.func1 = GameAction.RETRY
        assertEquals(9, model.keyAt(80f, 280f))
    }

    @Test fun aKeyStaysSelectedUntilAnotherIsTouched() {
        model.grab(640f, 360f)
        assertEquals(0, model.selected)
        assertNull(model.held)
        model.grab(80f, 520f); model.drop()
        model.grab(640f, 360f); model.drop()
        assertEquals(1, model.selected)
        model.grab(960f, 520f); model.drop()
        assertEquals(8, model.selected)
    }

    @Test fun theSelectedKeyCanBeMovedFromBesideIt() {
        model.grab(80f, 520f); model.drop()
        move(640f, 360f, 655f, 340f)
        assertEquals(95f, left.x)
        assertEquals(500f, left.y)
        config.spread = 1f
        move(640f, 360f, 650f, 360f)
        assertEquals(105f, left.x)
    }

    @Test fun aKeyKeepsItsDistanceToTheFinger() {
        model.grab(100f, 500f)
        model.drag(300f, 350f)
        assertEquals(280f, model.held!!.x)
        assertEquals(370f, model.held!!.y)
        assertEquals("not stored before it lands", 80f, left.x)
        model.drop()
        assertNull(model.held)
        assertEquals(280f, left.x)
        assertEquals(370f, left.y)
    }

    @Test fun aNewGripLeavesTheKeyWhereItIs() {
        model.grab(80f, 520f)
        model.grip(95f, 530f)
        model.drag(96f, 530f)
        assertEquals(81f, model.held!!.x)
        assertEquals(520f, model.held!!.y)
    }

    @Test fun aCancelledDragChangesNothing() {
        model.grab(80f, 520f)
        model.drag(700f, 100f)
        model.cancel()
        assertEquals(80f, left.x)
        assertEquals(520f, left.y)
        assertEquals(1, model.selected)
    }

    @Test fun landingRoundsToTheGridLikeTechmino() {
        val landings = listOf(
            Triple(1, 218f, 334f), Triple(10, 220f, 330f), Triple(20, 220f, 340f),
            Triple(40, 200f, 320f), Triple(60, 240f, 360f), Triple(80, 240f, 320f),
        )
        for ((unit, x, y) in landings) {
            left.x = 80f; left.y = 520f
            model.snap = unit
            move(80f, 520f, 217.6f, 334.4f)
            assertEquals("x at $unit", x, left.x)
            assertEquals("y at $unit", y, left.y)
        }
        model.snap = 40
        left.x = 80f; left.y = 520f
        move(80f, 520f, 100f, 540f) // exactly between two lines: up, as floor(v + .5) does
        assertEquals(120f, left.x)
        assertEquals(560f, left.y)
    }

    @Test fun aTapAlreadyAlignsTheKey() {
        left.x = 83f
        model.snap = 20
        model.grab(83f, 520f)
        model.drop()
        assertEquals(80f, left.x)
    }

    @Test fun aSpreadKeyIsGrabbedWhereItIsShown() {
        config.spread = 1f
        assertEquals(-80f, model.shownX(left))
        assertEquals(1, model.keyAt(-80f, 520f))
        assertEquals("between keys 1 and 2", 0, model.keyAt(40f, 520f))
        assertEquals(1360f, model.shownX(config.org[2]))
        assertEquals(3, model.keyAt(1360f, 520f))
    }

    @Test fun aSpreadKeyLandsWhereItWasLetGo() {
        config.spread = .5f
        for (shown in listOf(-100f, 50f, 333f, 559f, 721f, 900f, 1400f)) {
            model.grab(model.shownX(left), left.y)
            model.drag(shown, 300f)
            assertEquals(shown, model.held!!.x)
            model.drop()
            assertEquals("released at $shown", shown, model.shownX(left))
        }
    }

    @Test fun aKeyDroppedInTheGapGoesToTheNearestReachableSpot() {
        config.spread = 1f // nothing but the middle, 640, can be shown between 480 and 800
        for ((released, landed) in listOf(500f to 479f, 570f to 640f, 640f to 640f, 700f to 640f, 790f to 801f)) {
            model.grab(model.shownX(left), left.y)
            model.drag(released, 300f)
            model.drop()
            assertEquals("released at $released", landed, model.shownX(left))
        }
    }

    @Test fun theMiddleIsNotAGridLineAtSixty() {
        config.spread = 1f
        model.snap = 60
        for ((released, stored) in listOf(610f to 600f, 670f to 660f)) {
            model.grab(model.shownX(left), left.y)
            model.drag(released, 300f)
            model.drop()
            assertEquals("released at $released", stored, left.x)
        }
    }

    @Test fun aKeyNeverLeavesTheScreen() {
        config.org[0].r = 10f
        for (spread in listOf(0f, .5f, 1f)) for (unit in listOf(1, 10, 20, 40, 60, 80)) {
            config.spread = spread
            model.snap = unit
            for (x in listOf(-900f, 2200f)) for (y in listOf(-900f, 2200f)) {
                model.grab(model.shownX(left), left.y)
                model.drag(x, y)
                model.drop()
                val at = "spread $spread, unit $unit: ${model.shownX(left)}, ${left.y}"
                assertTrue(at, model.shownX(left) in -160f..1440f)
                assertTrue(at, left.y in 0f..720f)
                assertTrue("$at is on the grid", left.x % unit == 0f && left.y % unit == 0f)
            }
        }
    }

    @Test fun theSizeSliderIsTechminos() {
        model.size = 3
        assertTrue("nothing selected, nothing resized", config.org.all { it.r == 80f })
        model.grab(80f, 520f); model.drop()
        assertEquals(7, model.size)
        for (v in 0..19) {
            model.size = v
            assertEquals((v + 1) * 10f, left.r)
            assertEquals(v, model.size)
        }
    }

    @Test fun defaultCyclesThroughTheFivePresets() {
        model.grab(80f, 520f); model.drop()
        assertEquals(listOf(1, 2, 3, 4, 5, 1, 2), List(7) { model.nextPreset() })
        assertEquals(0, model.selected)
        model.enter()
        assertEquals(1, model.nextPreset())
    }

    /** A click can still arrive while the next touch is already on a key. */
    @Test fun aPresetEndsADragThatIsUnderWay() {
        model.grab(80f, 520f)
        model.drag(300f, 300f)
        model.nextPreset()
        assertNull(model.held)
        model.drag(400f, 400f); model.drop()
        assertEquals(1, presetOf(config.org))
    }

    @Test fun loadingALayoutWithoutTheHeldKeyEndsTheDrag() {
        model.grab(80f, 520f)
        left.ava = false
        model.reloaded()
        assertNull(model.held)
        model.drag(400f, 400f); model.drop()
        assertEquals(80f, left.x)
    }

    @Test fun aKeyThatIsGoneAfterLoadingIsDeselected() {
        model.grab(80f, 520f); model.drop()
        model.reloaded()
        assertEquals(1, model.selected)
        left.ava = false
        model.reloaded()
        assertEquals(0, model.selected)
    }
}
