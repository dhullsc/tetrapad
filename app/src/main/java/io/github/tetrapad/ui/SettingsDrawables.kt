package io.github.tetrapad.ui

import android.R.attr.state_checked
import android.R.attr.state_focused
import android.R.attr.state_pressed
import android.R.attr.state_selected
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VKey
import io.github.tetrapad.vk.VkRenderer

/** A drawable that repaints whenever the state of its view changes. */
internal abstract class SettingsDrawable : Drawable() {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    protected fun has(attr: Int): Boolean = attr in state

    protected fun Canvas.fill(left: Float, top: Float, right: Float, bottom: Float, color: Int) {
        paint.color = color
        drawRect(left, top, right, bottom, paint)
    }

    override fun isStateful() = true
    override fun onStateChange(state: IntArray): Boolean {
        invalidateSelf()
        return true
    }
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * The block everything on the pages is made of. Pressing swaps its lit and its dark edge, so it reads as pushed in.
 * [showsOn] = turn bright while the view is checked or selected.
 */
internal class SettingsSlab(look: SettingsLook, tone: Tone = Tone.CONTROL, private val showsOn: Boolean = true) : SettingsDrawable() {
    enum class Tone(val fill: Int, val pressed: Int, val lit: Int, val dark: Int) {
        SECTION(0xFF191D29.toInt(), 0xFF232939.toInt(), 0xFF2C3349.toInt(), 0xFF0A0C12.toInt()),
        CONTROL(0xFF262C3F.toInt(), 0xFF35405F.toInt(), 0xFF3B4564.toInt(), 0xFF141824.toInt()),
        ON(0xFF3A4781.toInt(), 0xFF4A5AA0.toInt(), 0xFF6073CC.toInt(), 0xFF20284C.toInt()),
        DANGER(0xFF7A2C3E.toInt(), 0xFF93394D.toInt(), 0xFFB9536A.toInt(), 0xFF451621.toInt()),
    }

    var tone = tone
        set(value) {
            field = value
            invalidateSelf()
        }
    private val edge = look.px(2f)

    override fun draw(canvas: Canvas) {
        val pressed = has(state_pressed)
        val now = if (showsOn && (has(state_checked) || has(state_selected))) Tone.ON else tone
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        canvas.fill(left, top, right, bottom, if (pressed) now.pressed else now.fill)
        canvas.fill(left, top, right, top + edge, if (pressed) now.dark else now.lit)
        canvas.fill(left, bottom - edge, right, bottom, if (pressed) now.lit else now.dark)
        if (has(state_focused)) {
            canvas.fill(left, top, left + edge, bottom, SettingsLook.ACCENT)
            canvas.fill(right - edge, top, right, bottom, SettingsLook.ACCENT)
        }
    }
}

/** The square on/off mark at the end of a switch row. */
internal class SettingsSwitchMark(look: SettingsLook) : SettingsDrawable() {
    private val width = look.dp(36)
    private val height = look.dp(20)
    private val inset = look.px(2f)

    init { setBounds(0, 0, width, height) }

    override fun getIntrinsicWidth() = width
    override fun getIntrinsicHeight() = height

    override fun draw(canvas: Canvas) {
        val on = has(state_checked)
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        canvas.fill(left, top, left + width, top + height, if (on) 0xFF5264B8.toInt() else 0xFF11141D.toInt())
        val knob = width / 2f - inset
        val x = if (on) left + width / 2f else left + inset
        canvas.fill(x, top + inset, x + knob, top + height - inset, if (on) SettingsLook.BRIGHT else 0xFF4A5375.toInt())
    }
}

/** One key as an icon, drawn by the renderer the game uses. Dimmed while the view it belongs to is unchecked. */
internal class SettingsKeyIcon(
    look: SettingsLook, private val renderer: VkRenderer, private val id: Int, sizeDp: Int, private val dims: Boolean,
    private val drawn: ControlsConfig,
) : SettingsDrawable() {
    private val size = look.dp(sizeDp)
    private val key = VKey(true, 0f, 0f, 80f)

    init { setBounds(0, 0, size, size) }

    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size

    override fun draw(canvas: Canvas) {
        drawn.alpha = if (dims && !has(state_checked)) .25f else .9f
        canvas.save()
        canvas.translate(bounds.exactCenterX(), bounds.exactCenterY())
        canvas.scale(size / 160f, size / 160f)
        renderer.drawPreview(canvas, id, key, drawn, highlight = false)
        canvas.restore()
    }
}
