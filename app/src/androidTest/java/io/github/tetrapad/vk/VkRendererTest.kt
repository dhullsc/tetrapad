package io.github.tetrapad.vk

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.tetrapad.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws keys into a 200x200 bitmap. With a radius of 100 its pixels are the texture units of virtualKey.lua.
 * On black, where the glow can't be seen, a pixel is as bright as Techmino's white is opaque there.
 */
@RunWith(AndroidJUnit4::class)
class VkRendererTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = VkRenderer(context)

    /** Each shape's two lines, seen from the centre: towards a corner (or the right), then towards the middle of an edge. */
    @Test fun outlinesAreWhereTheTablesPutThem() {
        outlines(skin = 1, degrees = 0.0, outer = 98.0, inner = 90.0)
        outlines(skin = 1, degrees = 45.0, outer = 98.0, inner = 90.0)
        outlines(skin = 2, degrees = 0.0, outer = 98.0, inner = 90.0)
        outlines(skin = 2, degrees = 22.5, outer = 90.5, inner = 83.1)
        outlines(skin = 3, degrees = 0.0, outer = 98.0, inner = 90.0)
        outlines(skin = 3, degrees = 30.0, outer = 84.9, inner = 77.9)
        outlines(skin = 4, degrees = 0.0, outer = 98.0, inner = 89.0)
        outlines(skin = 4, degrees = 45.0, outer = 69.3, inner = 62.9)
        outlines(skin = 5, degrees = 45.0, outer = 97.6, inner = 86.3)
        outlines(skin = 5, degrees = 0.0, outer = 69.0, inner = 61.0)
    }

    private fun outlines(skin: Int, degrees: Double, outer: Double, inner: Double) {
        val key = draw(ControlsConfig(skin = skin, icon = false, alpha = 1f)) {}
        fun at(distance: Double): Int {
            val angle = Math.toRadians(degrees)
            return key.white((100 + distance * cos(angle)).toInt(), (100 + distance * sin(angle)).toInt())
        }
        val seen = listOf(0.0, inner, (inner + outer) / 2, outer).map(::at)
        assertTrue("skin $skin at $degrees degrees: $seen", seen[0] == 0 && seen[1] > 200 && seen[2] < 60 && seen[3] > 200)
    }

    @Test fun everyKeyShowsItsOwnIcon() {
        val sheet = BitmapFactory.decodeResource(context.resources, R.drawable.techmino_virtualkey)
        assertEquals("not scaled for density", 450, sheet.width)
        for (id in 1..ControlsConfig.KEY_COUNT) {
            val key = draw(ControlsConfig(alpha = 1f), id) {}
            for (y in 0 until 90) for (x in 0 until 90) {
                val expected = Color.alpha(sheet.getPixel((id - 1) % 5 * 90 + x, (id - 1) / 5 * 90 + y))
                assertEquals("icon $id at $x,$y", expected.toFloat(), key.white(55 + x, 55 + y).toFloat(), 3f)
            }
        }
    }

    @Test fun heldKeysGlowAndNewPressesRipple() {
        val config = ControlsConfig(alpha = 1f)
        assertWhite(.4f, draw(config) { isDown = true }, 170)
        assertWhite(0f, draw(config) { isDown = false }, 170)
        val rippling = draw(config) { r = 50f; pressTime = 5f }
        assertWhite(.4f, rippling, 100 + (50 * 1.2f * .98f).toInt())
        assertWhite(0f, rippling, 100 + 70)
    }

    @Test fun iconsJumpOutOnAPress() {
        val config = ControlsConfig(alpha = 1f)
        assertWhite(0f, draw(config) {}, 76)
        assertWhite(1f, draw(config) { pressTime = 10f }, 76)
    }

    @Test fun withoutIconsOnlyNewPressesLightUp() {
        val config = ControlsConfig(icon = false, alpha = .5f)
        assertWhite(.4f, draw(config) { isDown = true; pressTime = 10f }, 100)
        assertWhite(0f, draw(config) { isDown = true }, 100)
    }

    @Test fun theBlinkIsDimmerThanTheKey() {
        val bitmap = sheet(Color.BLACK)
        renderer.drawPreview(Canvas(bitmap), 1, VKey(true, 0f, 100f, 100f), ControlsConfig(alpha = .5f), highlight = true, x = 100f)
        assertWhite(.31f, bitmap, 170)
    }

    /** At Techmino's own opacity, along the line from the middle of the key to the right. */
    @Test fun aGlowKeepsEveryShapeVisibleOnWhite() {
        for (skin in 1..5) {
            val key = draw(ControlsConfig(skin = skin, icon = false, alpha = .3f), on = Color.WHITE) { r = 50f }
            val shades = List(100) { key.white(100 + it, 100) }
            assertTrue("skin $skin: $shades", shades.min() < 215 && shades.first() == 255 && shades.last() == 255)
        }
        for (id in 1..ControlsConfig.KEY_COUNT) {
            val key = draw(ControlsConfig(alpha = .3f), id, Color.WHITE) {}
            val darkest = (55 until 145).minOf { y -> (55 until 145).minOf { x -> key.white(x, y) } }
            assertTrue("icon $id: $darkest", darkest < 215)
        }
    }

    @Test fun unavailableKeysAreNotDrawn() {
        val nothing = draw(ControlsConfig(alpha = 1f)) { ava = false; isDown = true; pressTime = 10f }
        assertTrue(nothing.sameAs(sheet(Color.BLACK)))
    }

    private fun draw(config: ControlsConfig, id: Int = 1, on: Int = Color.BLACK, state: LiveKey.() -> Unit): Bitmap {
        val key = LiveKey().apply { ava = true; x = 100f; y = 100f; r = 100f }.apply(state)
        val bitmap = sheet(on)
        renderer.draw(Canvas(bitmap), id, key, config)
        return bitmap
    }

    private fun sheet(color: Int) = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun Bitmap.white(x: Int, y: Int) = Color.red(getPixel(x, y))

    private fun assertWhite(expected: Float, bitmap: Bitmap, x: Int) =
        assertEquals("white at $x", expected * 255, bitmap.white(x, 100).toFloat(), 3f)
}
