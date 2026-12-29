// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.vk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import io.github.tetrapad.R
import io.github.tetrapad.input.GameAction
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Techmino's VK.draw / VK.preview for a single key, in VkSpace units (canvas already transformed).
 *
 * Techmino draws each shape once into a 200x200 texture and scales that by radius / 100. Here the shapes are paths in the
 * same texture units, centred on 0,0 and scaled the same way: every number can be compared with virtualKey.lua, and the
 * lines stay sharp at any size.
 *
 * One thing is new. Some of TETR.IO's backgrounds are bright photos, on which thin white lines get lost, so everything
 * white has a dark glow around it. On black there is nothing to see of that.
 */
class VkRenderer(context: Context) {
    /** By C29H25N3O5, see NOTICE. White on transparent, 90x90 each, five to a row, key id 1 first. */
    private val icons = BitmapFactory.decodeResource(context.resources, R.drawable.techmino_virtualkey).apply { prepareToDraw() }
    private val cell = Rect()
    private val target = RectF()

    private val image = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dark = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = Color.BLACK }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val outline = stroke(4f)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val frame = stroke(2f)
    private val glyph = stroke(4f).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    private val iconGlows = Array(ControlsConfig.KEY_COUNT) { glowAround(CELL) { canvas -> picture(canvas, it + 1, 1f, 1f) } }

    fun draw(canvas: Canvas, id: Int, key: LiveKey, config: ControlsConfig, alphaMul: Float = 1f) {
        if (!key.ava) return
        val skin = SKINS[config.skin - 1]
        val a = config.alpha * alphaMul
        val r = key.r
        val t = key.pressTime
        canvas.save()
        canvas.translate(key.x, key.y)
        button(canvas, skin, r, a)
        if (config.icon) {
            icon(canvas, id, r * .01f + t * .024f, a)
            if (t > 0f) ripple(canvas, skin, r, t, a)
            if (key.isDown) shape(canvas, skin.hold, fill, r, a * .4f)
        } else if (t > 0f) {
            shape(canvas, skin.hold, fill, r, a * t * .08f)
            ripple(canvas, skin, r, t, a)
        }
        canvas.restore()
    }

    /**
     * VK.preview: static key for the editor; [highlight] is Techmino's blink on the selected key, so it is only true for
     * half the time (`TIME()%.26<.13`). The editor keeps that time, as it has to redraw for it anyway.
     */
    fun drawPreview(canvas: Canvas, id: Int, key: VKey, config: ControlsConfig, highlight: Boolean, x: Float = key.x) {
        if (!key.ava) return
        val skin = SKINS[config.skin - 1]
        canvas.save()
        canvas.translate(x, key.y)
        button(canvas, skin, key.r, config.alpha)
        if (highlight) shape(canvas, skin.hold, fill, key.r, config.alpha * .62f)
        if (config.icon) icon(canvas, id, key.r * .01f, config.alpha)
        canvas.restore()
    }

    /** One of the small in-game widgets (WIDGET.newKey, 60 units square) centred on [x], [y]. [pressed] is 0..1. */
    fun drawWidget(canvas: Canvas, action: GameAction, x: Float, y: Float, pressed: Float, alpha: Float) {
        val icon = when (action) {
            GameAction.RETRY -> RETRY_ICON
            GameAction.CHAT -> CHAT_ICON
            else -> EXIT_ICON
        }
        canvas.save()
        canvas.translate(x, y)
        canvas.drawRoundRect(WIDGET, 4f, 4f, shade.at(alpha))
        canvas.drawRoundRect(WIDGET, 3f, 3f, frame.at(alpha))
        if (pressed > 0f) canvas.drawRoundRect(WIDGET, 3f, 3f, fill.at(alpha * .4f * pressed))
        canvas.drawPath(icon, glyph.at(alpha))
        canvas.restore()
    }

    private fun button(canvas: Canvas, skin: Skin, r: Float, alpha: Float) {
        glow(canvas, skin.glow, r * .01f, alpha)
        shape(canvas, skin.outer, outline, r, alpha)
        shape(canvas, skin.inner, outline, r, alpha)
    }

    /** Grows from the button's own size to 1.4 times that while it fades. */
    private fun ripple(canvas: Canvas, skin: Skin, r: Float, t: Float, alpha: Float) =
        shape(canvas, skin.outer, outline, r * (1.4f - t * .04f), alpha * t * .08f)

    private fun shape(canvas: Canvas, path: Path, paint: Paint, r: Float, alpha: Float) {
        canvas.save()
        canvas.scale(r * .01f, r * .01f)
        canvas.drawPath(path, paint.at(alpha))
        canvas.restore()
    }

    private fun icon(canvas: Canvas, id: Int, scale: Float, alpha: Float) {
        glow(canvas, iconGlows[id - 1], scale, alpha)
        picture(canvas, id, scale, alpha)
    }

    private fun glow(canvas: Canvas, glow: Bitmap, scale: Float, alpha: Float) {
        val half = glow.width / 2f * scale
        target.set(-half, -half, half, half)
        canvas.drawBitmap(glow, null, target, dark.at(alpha))
    }

    private fun picture(canvas: Canvas, id: Int, scale: Float, alpha: Float) {
        val left = (id - 1) % 5 * CELL
        val top = (id - 1) / 5 * CELL
        cell.set(left, top, left + CELL, top + CELL)
        val half = CELL / 2 * scale
        target.set(-half, -half, half, half)
        canvas.drawBitmap(icons, cell, target, image.at(alpha))
    }

    private fun Paint.at(alpha: Float): Paint {
        this.alpha = (alpha * 255f + .5f).toInt()
        return this
    }

    /** One shape's entries in buttonImages (both outlines), rippleImages (the outer one) and holdImages. */
    private class Skin(val outer: Path, val inner: Path, val hold: Path) {
        val glow by lazy {
            glowAround(200) { canvas ->
                canvas.drawPath(outer, stroke(4f))
                canvas.drawPath(inner, stroke(4f))
            }
        }
    }

    private companion object {
        const val CELL = 90
        val WIDGET = RectF(-30f, -30f, 30f, 30f)

        val SKINS = arrayOf(
            Skin(circle(98f), circle(90f), circle(86f)),
            Skin(polygon(8, 98f), polygon(8, 90f), polygon(8, 86f)),
            Skin(polygon(6, 98f), polygon(6, 90f), polygon(6, 85f)),
            Skin(polygon(4, 98f), polygon(4, 89f), polygon(4, 83f)),
            Skin(square(69f), square(61f), square(57f)),
        )

        val RETRY_ICON = Path().apply {
            arcTo(-13f, -12f, 11f, 12f, 25f, 290f, true)
            lineTo(13f, -3f)
            moveTo(13f, -13f)
            lineTo(13f, -3f)
            lineTo(3f, -3f)
        }
        val EXIT_ICON = Path().apply {
            moveTo(0f, -14f)
            lineTo(-14f, -14f)
            lineTo(-14f, 14f)
            lineTo(0f, 14f)
            moveTo(-4f, 0f)
            lineTo(15f, 0f)
            moveTo(8f, -7f)
            lineTo(15f, 0f)
            lineTo(8f, 7f)
        }
        val CHAT_ICON = Path().apply {
            moveTo(-6f, 8f)
            lineTo(-6f, 16f)
            lineTo(3f, 8f)
            lineTo(15f, 8f)
            lineTo(15f, -13f)
            lineTo(-15f, -13f)
            lineTo(-15f, 8f)
            close()
        }

        /** The soft edge around what [draw] draws, centred on 0,0, in a square of [size]. As dark as three layers of blur make it. */
        fun glowAround(size: Int, draw: (Canvas) -> Unit): Bitmap {
            val shape = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
            draw(Canvas(shape).apply { translate(size / 2f, size / 2f) })
            val blur = shape.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.OUTER) }, null)
            val glow = Bitmap.createBitmap(blur.width, blur.height, Bitmap.Config.ALPHA_8)
            Canvas(glow).run { repeat(3) { drawBitmap(blur, 0f, 0f, null) } }
            return glow.apply { prepareToDraw() }
        }

        fun stroke(width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = width
        }

        fun circle(r: Float) = Path().apply { addCircle(0f, 0f, r, Path.Direction.CW) }

        fun square(half: Float) = Path().apply { addRect(-half, -half, half, half, Path.Direction.CW) }

        /** love.graphics.circle with few segments: the first corner is at angle 0, so four of them make a diamond. */
        fun polygon(corners: Int, r: Float) = Path().apply {
            for (i in 0 until corners) {
                val angle = 2 * PI * i / corners
                val x = (r * cos(angle)).toFloat()
                val y = (r * sin(angle)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
}
