package io.github.tetrapad.vk

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.tetrapad.input.GameAction
import io.github.tetrapad.input.GameAction.CHAT
import io.github.tetrapad.input.GameAction.EXIT
import io.github.tetrapad.input.GameAction.HARD_DROP
import io.github.tetrapad.input.GameAction.HOLD
import io.github.tetrapad.input.GameAction.MOVE_LEFT
import io.github.tetrapad.input.GameAction.MOVE_RIGHT
import io.github.tetrapad.input.GameAction.RETRY
import io.github.tetrapad.input.GameAction.ROTATE_CW
import io.github.tetrapad.input.GameAction.TARGET_1
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.TreeMap

@RunWith(AndroidJUnit4::class)
class TouchControlsViewTest {
    @Test fun pressHoldAndRelease() = stage {
        down(0, MOVE_LEFT)
        expect("+MOVE_LEFT")
        repeat(3) { move(0, MOVE_LEFT, dx = 10f * it) }
        expect("+MOVE_LEFT")
        up(0)
        expect("+MOVE_LEFT", "-MOVE_LEFT")
        expectBelow()
    }

    @Test fun slidingOffReleasesAndSlidingBackDoesNothing() = stage {
        down(0, MOVE_LEFT)
        move(0, MOVE_LEFT, dx = 79f)
        expect("+MOVE_LEFT")
        move(0, MOVE_LEFT, dx = 81f)
        expect("+MOVE_LEFT", "-MOVE_LEFT")
        move(0, MOVE_LEFT)
        up(0)
        expect("+MOVE_LEFT", "-MOVE_LEFT")
    }

    @Test fun slidingOntoAKeyDoesNothing() = stage {
        down(0, HARD_DROP)
        move(0, MOVE_RIGHT)
        up(0)
        expect("+HARD_DROP", "-HARD_DROP")
    }

    @Test fun fingersOnDifferentKeysAreIndependent() = stage {
        down(0, MOVE_LEFT)
        down(1, ROTATE_CW)
        up(1)
        down(1, HARD_DROP)
        up(0)
        up(1)
        expect("+MOVE_LEFT", "+ROTATE_CW", "-ROTATE_CW", "+HARD_DROP", "-MOVE_LEFT", "-HARD_DROP")
    }

    @Test fun secondFingerPressesAHeldKeyAgain() = stage {
        down(0, HARD_DROP)
        down(1, HARD_DROP, dx = 40f)
        expect("+HARD_DROP", "+HARD_DROP")
        up(1)
        expect("+HARD_DROP", "+HARD_DROP", "-HARD_DROP")
        up(0)
        expect("+HARD_DROP", "+HARD_DROP", "-HARD_DROP")
    }

    @Test fun aKeyIsReleasedEvenIfTheFingerLiftsElsewhere() = stage {
        down(0, MOVE_LEFT)
        down(1, ROTATE_CW)
        up(0, CENTRE_X, CENTRE_Y)
        expect("+MOVE_LEFT", "+ROTATE_CW", "-MOVE_LEFT")
        up(1, HOLD)
        expect("+MOVE_LEFT", "+ROTATE_CW", "-MOVE_LEFT", "-ROTATE_CW")
    }

    /** The finger lifts nearest to MOVE_RIGHT, which it never pressed, but still inside MOVE_LEFT, which it holds. */
    @Test fun aKeyIsReleasedEvenIfAnotherOneCoversIt() {
        val org = ControlsConfig.defaultLayout().also { it[1].x = it[0].x + 100f }
        stage(ControlsConfig(org)) {
            down(0, MOVE_LEFT, dx = -40f)
            move(0, MOVE_LEFT, dx = 65f)
            expect("+MOVE_LEFT")
            up(0)
            expect("+MOVE_LEFT", "-MOVE_LEFT")
        }
    }

    @Test fun cancelReleasesEverything() = stage {
        down(0, MOVE_LEFT)
        down(1, ROTATE_CW)
        down(2, EXIT)
        cancel()
        expect("+MOVE_LEFT", "+ROTATE_CW", "+EXIT", "-MOVE_LEFT", "-ROTATE_CW", "-EXIT")
    }

    @Test fun hidingReleasesFirstAndIgnoresEverythingAfter() = stage {
        down(0, MOVE_LEFT)
        controls.setControlsVisible(false)
        expect("+MOVE_LEFT", "-MOVE_LEFT")
        move(0, MOVE_LEFT, dx = 5f)
        up(0)
        down(0, ROTATE_CW)
        up(0)
        expect("+MOVE_LEFT", "-MOVE_LEFT")
        expectBelow("down", "up")
    }

    @Test fun nothingIsLeftOnScreenAfterFadingOut() {
        lateinit var view: TouchControlsView
        stage {
            view = controls
            controls.setControlsVisible(false)
            assertEquals(View.VISIBLE, view.visibility)
        }
        val deadline = SystemClock.uptimeMillis() + 2000
        while (view.visibility == View.VISIBLE && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(10)
        assertEquals(View.INVISIBLE, view.visibility)
    }

    @Test fun touchesCountFromTheMomentTheControlsAreShown() = stage(shown = false) {
        down(0, MOVE_LEFT)
        up(0)
        expectBelow("down", "up")
        controls.setControlsVisible(true)
        down(0, MOVE_LEFT)
        expect("+MOVE_LEFT")
    }

    @Test fun aMissFallsThroughAndALaterFingerStillFindsItsKey() = stage {
        down(0, CENTRE_X, CENTRE_Y)
        expectBelow("down")
        down(1, MOVE_LEFT)
        expect("+MOVE_LEFT")
        move(0, HARD_DROP) // the page's finger, wherever it goes
        down(2, ROTATE_CW)
        up(1)
        up(2)
        expect("+MOVE_LEFT", "+ROTATE_CW", "-MOVE_LEFT", "-ROTATE_CW")
        up(0)
        assertEquals("up", below.last())
        assertTrue("cancel" !in below)
    }

    @Test fun aNearMissDoesNothingAtAll() = stage {
        for ((x, y) in listOf(80f to 610f, 200f to 520f, 240f to 25f)) {
            down(0, x, y)
            up(0)
        }
        expect()
        expectBelow()
        // A banner reaching down to a key is still the page's.
        controls.setTopInset(space.pxY(390f))
        down(0, 200f, 380f)
        expectBelow("down")
    }

    @Test fun losingWindowFocusVisibilityOrSizeReleasesEverything() {
        val detached = View::class.java.getDeclaredMethod("onDetachedFromWindow").apply { isAccessible = true }
        val losses = listOf<Stage.() -> Unit>(
            { detached.invoke(controls) },
            { controls.onWindowFocusChanged(false) },
            { controls.onVisibilityAggregated(false) },
            { controls.layout(0, 0, 2000, 1080) },
            { controls.applyConfig(ControlsConfig()) },
            { controls.releaseAll() },
        )
        for (lose in losses) stage {
            down(0, MOVE_LEFT)
            down(1, EXIT)
            lose()
            expect("+MOVE_LEFT", "+EXIT", "-MOVE_LEFT", "-EXIT")
            cancel()
            expect("+MOVE_LEFT", "+EXIT", "-MOVE_LEFT", "-EXIT")
        }
    }

    @Test fun functionKeysOnlyExistWithAnAction() {
        stage {
            down(0, 80f, 280f)
            expect()
            expectBelow("down")
        }
        stage(ControlsConfig(func1 = TARGET_1)) {
            down(0, 80f, 280f)
            up(0)
            expect("+TARGET_1", "-TARGET_1")
        }
    }

    @Test fun smallKeysHoldLikeTheOthers() = stage {
        down(0, EXIT)
        move(0, EXIT, dx = 5f)
        expect("+EXIT")
        down(1, EXIT)
        up(1)
        up(0)
        expect("+EXIT", "+EXIT", "-EXIT")
        down(0, RETRY)
        move(0, EXIT)
        up(0)
        expect("+EXIT", "+EXIT", "-EXIT", "+RETRY", "-RETRY")
    }

    @Test fun theNearerOneTakesTheTouchWhereKeysOverlap() {
        fun hit(layout: List<VKey>, x: Float, y: Float, expected: String) = stage(ControlsConfig(layout)) {
            down(0, x, y)
            expect("+$expected")
            up(0)
            expect("+$expected", "-$expected")
        }
        // Techmino's fifth layout: a row of small keys along the top.
        val row = ControlsConfig.defaultLayout().also { VkPresets.apply(5, it) }
        hit(row, 190f, 8f, "EXIT")
        hit(row, 190f, 25f, "EXIT")
        hit(row, 190f, 50f, "ROTATE_CCW")
        hit(row, 225f, 50f, "ROTATE_CW")
        // A large key just below: its edge is nearer to the middle of EXIT, but not on what is drawn of it.
        val large = ControlsConfig.defaultLayout().also { it[5].x = 190f; it[5].y = 130f }
        hit(large, 190f, 60f, "HARD_DROP")
    }

    /** In the fifth layout ROTATE_CW reaches into the touch area of EXIT. The finger on it must not keep EXIT down. */
    @Test fun aFingerOnAKeyDoesNotHoldTheSmallKeyItCovers() {
        val row = ControlsConfig.defaultLayout().also { VkPresets.apply(5, it) }
        stage(ControlsConfig(row)) {
            down(0, 225f, 50f)
            down(1, 190f, 10f)
            up(1, CENTRE_X, CENTRE_Y)
            expect("+ROTATE_CW", "+EXIT", "-EXIT")
            up(0)
            expect("+ROTATE_CW", "+EXIT", "-EXIT", "-ROTATE_CW")
        }
    }

    @Test fun keysThatFollowedAFingerAreBackInPlaceNextTime() = stage(ControlsConfig(tuning = VkTuning(track = true))) {
        repeat(9) {
            down(0, MOVE_LEFT, dx = 70f)
            up(0)
        }
        keys.clear()
        down(0, MOVE_LEFT, dx = -40f)
        up(0)
        expect()
        controls.setControlsVisible(false)
        controls.setControlsVisible(true)
        down(0, MOVE_LEFT, dx = -40f)
        expect("+MOVE_LEFT")
    }

    @Test fun chatReplacesRetryInMultiplayer() = stage {
        down(0, RETRY)
        controls.setMultiplayer(true)
        up(0)
        expect("+RETRY", "-RETRY")
        down(0, RETRY)
        up(0)
        expect("+RETRY", "-RETRY", "+CHAT", "-CHAT")
    }

    @Test fun smallKeysAreAtLeast48dpEachWay() = stage {
        val dp = context.resources.displayMetrics.density
        /** One touch in the middle of every dp. */
        fun hits(x: (Float) -> Float, y: (Float) -> Float) = List(300) {
            keys.clear()
            val px = (it + .5f) * dp
            down(0, space.toX(x(px)), space.toY(y(px)))
            up(0)
            keys.firstOrNull()
        }
        val across = hits({ space.pxX(155f) - 150 * dp + it }, { space.pxY(25f) })
        assertTrue("$across", across.count { it == "+RETRY" } >= 48 && across.count { it == "+EXIT" } >= 48)
        assertEquals("one run each: $across", listOf(null, "+RETRY", "+EXIT", null), across.fold(listOf<String?>()) { runs, hit ->
            if (runs.isNotEmpty() && runs.last() == hit) runs else runs + hit
        })
        for (action in listOf(RETRY, EXIT)) {
            val down = hits({ space.pxX(spot(action).x) }, { it })
            assertTrue("$down", down.count { it == "+$action" } >= 48)
        }
    }

    @Test fun spreadMovesTheKeysToTheScreenEdges() = stage(ControlsConfig(spread = 1f)) {
        val margin = space.toX(0f)
        down(0, margin + 80f, 520f)
        down(1, space.toX(2400f) - 80f, 520f)
        down(2, margin + 190f, 25f)
        expect("+MOVE_LEFT", "+ROTATE_CW", "+EXIT")
    }

    @Test fun aBannerPushesTheSmallKeysDownWithoutReleasingAnything() = stage {
        down(0, MOVE_LEFT)
        controls.setTopInset(250f)
        down(1, EXIT)
        up(1)
        expect("+MOVE_LEFT")
        val below = space.toY(250f) + 5f
        down(1, 120f, below)
        up(1)
        down(1, 190f, below)
        up(1)
        expect("+MOVE_LEFT", "+RETRY", "-RETRY", "+EXIT", "-EXIT")
        controls.setTopInset(0f)
        down(1, EXIT)
        up(1)
        up(0)
        expect("+MOVE_LEFT", "+RETRY", "-RETRY", "+EXIT", "-EXIT", "+EXIT", "-EXIT", "-MOVE_LEFT")
    }

    @Test fun aBannerPushesKeysOfTheLayoutDownToo() {
        val row = ControlsConfig.defaultLayout().also { VkPresets.apply(5, it) }
        stage(ControlsConfig(row)) {
            controls.setTopInset(250f)
            down(0, 250f, 50f)
            up(0)
            expect()
            down(0, 250f, space.toY(250f) + 5f)
            up(0)
            controls.setTopInset(0f)
            down(0, 250f, 50f)
            up(0)
            val key = "${config.actionFor(3)}"
            expect("+$key", "-$key", "+$key", "-$key")
        }
    }

    @Test fun keysCarryTheTimeOfTheirTouch() = stage {
        val times = mutableListOf<Long>()
        controls.onKey = { _, _ -> times += controls.eventTime }
        val now = SystemClock.uptimeMillis()
        lag = 500
        down(0, MOVE_LEFT)
        assertTrue("$times $now", times.last() in now - 500..now - 400)
        controls.releaseAll()
        assertTrue("$times $now", times.last() in now..now + 100)
    }

    /** Touches happen on the main thread. A failed assertion in [body] still fails the test. */
    private fun stage(config: ControlsConfig = ControlsConfig(), shown: Boolean = true, body: Stage.() -> Unit) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { Stage(config, shown).body() }

    /** A FrameLayout like MainActivity's, with something that takes every touch it is offered (the WebView) under the controls. */
    private class Stage(val config: ControlsConfig, shown: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val space = VkSpace().apply { resize(2400, 1080) }
        val keys = mutableListOf<String>()
        val below = mutableListOf<String>()
        val controls = TouchControlsView(context).apply {
            onKey = { action, down -> keys += (if (down) "+" else "-") + action }
            applyConfig(config)
        }
        private val root = FrameLayout(context).apply {
            addView(object : View(context) {
                override fun onTouchEvent(event: MotionEvent): Boolean {
                    below += NAMES.getValue(event.actionMasked)
                    return true
                }
            })
            addView(controls)
            measure(View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
            layout(0, 0, 2400, 1080)
        }
        /** Pointer id to position in Techmino units. */
        private val fingers = TreeMap<Int, Pair<Float, Float>>()
        private var downTime = 0L

        /** How long ago touches happened when they arrive, in milliseconds. */
        var lag = 0L

        init {
            if (shown) controls.setControlsVisible(true)
        }

        fun spot(action: GameAction) = when (action) {
            RETRY, CHAT -> VKey(true, 120f, 25f, 30f)
            EXIT -> VKey(true, 190f, 25f, 30f)
            else -> config.org[(1..ControlsConfig.KEY_COUNT).first { config.actionFor(it) == action } - 1]
        }

        fun down(finger: Int, on: GameAction, dx: Float = 0f) = down(finger, spot(on).x + dx, spot(on).y)
        fun down(finger: Int, x: Float, y: Float) {
            fingers[finger] = x to y
            if (fingers.size == 1) downTime = SystemClock.uptimeMillis()
            send(if (fingers.size == 1) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN, finger)
        }

        fun move(finger: Int, to: GameAction, dx: Float = 0f) {
            fingers[finger] = spot(to).x + dx to spot(to).y
            send(MotionEvent.ACTION_MOVE, fingers.firstKey())
        }

        fun up(finger: Int) {
            send(if (fingers.size == 1) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP, finger)
            fingers -= finger
        }
        fun up(finger: Int, at: GameAction) = up(finger, spot(at).x, spot(at).y)
        fun up(finger: Int, x: Float, y: Float) {
            fingers[finger] = x to y
            up(finger)
        }

        fun cancel() {
            send(MotionEvent.ACTION_CANCEL, fingers.firstKey())
            fingers.clear()
        }

        fun expect(vararg sequence: String) = assertEquals(sequence.toList(), keys)
        fun expectBelow(vararg sequence: String) = assertEquals(sequence.toList(), below)

        private fun send(action: Int, finger: Int) {
            val properties = fingers.keys.map { id ->
                MotionEvent.PointerProperties().apply { this.id = id; toolType = MotionEvent.TOOL_TYPE_FINGER }
            }
            val coords = fingers.values.map { (x, y) ->
                MotionEvent.PointerCoords().apply { this.x = space.pxX(x); this.y = space.pxY(y); pressure = 1f; size = 1f }
            }
            val event = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis() - lag, action or (fingers.headMap(finger).size shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                fingers.size, properties.toTypedArray(), coords.toTypedArray(), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
            )
            root.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    private companion object {
        /** Nowhere near a key. */
        const val CENTRE_X = 640f
        const val CENTRE_Y = 360f
        val NAMES = mapOf(
            MotionEvent.ACTION_DOWN to "down", MotionEvent.ACTION_UP to "up", MotionEvent.ACTION_MOVE to "move",
            MotionEvent.ACTION_CANCEL to "cancel", MotionEvent.ACTION_POINTER_DOWN to "pointer down", MotionEvent.ACTION_POINTER_UP to "pointer up",
        )
    }
}
