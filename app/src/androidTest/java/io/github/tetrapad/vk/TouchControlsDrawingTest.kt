package io.github.tetrapad.vk

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask
import kotlin.math.roundToInt

/** What [TouchControlsView] shows, and that it is where the touches count. Positions are in Techmino units. */
@RunWith(AndroidJUnit4::class)
class TouchControlsDrawingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val space = VkSpace().apply { resize(2400, 1080) }
    private lateinit var controls: TouchControlsView

    @Before fun create() = onMain {
        controls = TouchControlsView(instrumentation.targetContext).apply {
            applyConfig(ControlsConfig(alpha = .5f))
            layout(0, 0, 2400, 1080)
        }
    }

    @Test fun everythingFadesInWhereItIsTouched() {
        onMain {
            controls.setControlsVisible(true)
            assertEquals(listOf(0, 0), edges())
        }
        eventually(listOf(5, 5)) { edges() }
    }

    @Test fun aSmallKeyLightsUpWhileItIsHeld() {
        show()
        val corner = { white(190f + 22f, 25f + 22f) }
        assertEquals(0, onMain(corner))
        onMain { touch(MotionEvent.ACTION_DOWN, 190f, 25f) }
        eventually(2, corner)
        onMain { touch(MotionEvent.ACTION_UP, 190f, 25f) }
        eventually(0, corner)
    }

    @Test fun everySmallKeyHasItsOwnIcon() {
        show()
        onMain {
            val retry = picture(120f, 25f, 90)
            val exit = picture(190f, 25f, 90)
            controls.setMultiplayer(true)
            val chat = picture(120f, 25f, 90)
            assertFalse(retry.sameAs(exit) || exit.sameAs(chat) || chat.sameAs(retry))
        }
    }

    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
    @Test fun systemGesturesKeepOffTheKeysWhileTheyAreShown() = onMain {
        fun excluded() = listOf(80f to 520f, 190f to 25f, 640f to 360f).map { (x, y) ->
            controls.systemGestureExclusionRects.any { it.contains(space.pxX(x).toInt(), space.pxY(y).toInt()) }
        }
        assertEquals(listOf(false, false, false), excluded())
        controls.setControlsVisible(true)
        assertEquals("MOVE_LEFT, EXIT, the middle of the screen", listOf(true, true, false), excluded())
        controls.setControlsVisible(false)
        assertEquals(listOf(false, false, false), excluded())
    }

    private fun show() {
        onMain { controls.setControlsVisible(true) }
        eventually(listOf(5, 5)) { edges() }
    }

    /** The lines at the right of MOVE_LEFT and EXIT. */
    private fun edges() = listOf(white(80f + 78.4f, 520f), white(190f + 30f, 25f))

    /** How opaque the white is at one point, in tenths. */
    private fun white(x: Float, y: Float) = (Color.red(picture(x, y, 1).getPixel(0, 0)) / 25.5f).roundToInt()

    /** [size] pixels each way around a point, on black, where nothing but white can be seen. */
    private fun picture(x: Float, y: Float, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLACK)
        controls.draw(Canvas(bitmap).apply { translate(size / 2 - space.pxX(x), size / 2 - space.pxY(y)) })
        return bitmap
    }

    private fun touch(action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, space.pxX(x), space.pxY(y), 0)
        controls.onTouchEvent(event)
        event.recycle()
    }

    /** Frames follow the display, so whatever they change takes a moment. */
    private fun <T> eventually(expected: T, actual: () -> T) {
        val deadline = SystemClock.uptimeMillis() + 5000
        while (onMain(actual) != expected && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(10)
        assertEquals(expected, onMain(actual))
    }

    private fun <T> onMain(body: () -> T): T {
        val task = FutureTask(body)
        instrumentation.runOnMainSync(task)
        return task.get()
    }
}
