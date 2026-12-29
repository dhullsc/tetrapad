package io.github.tetrapad.ui

import android.R.attr.state_checked
import android.R.attr.state_pressed
import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.SeekBar

/**
 * The platform's SeekBar in our look, so that dragging inside a scrolling page, the back gesture next to it, a keyboard
 * and TalkBack all behave as users expect. [onSlide] gets every step the user makes; `settled` once the finger is off.
 */
@SuppressLint("ViewConstructor")
internal class SettingsSeek(private val look: SettingsLook, steps: Int, private val onSlide: (value: Int, settled: Boolean) -> Unit) :
    SeekBar(look.context, null, 0), SeekBar.OnSeekBarChangeListener {
    private var tracking = false
    private var finger = MotionEvent.INVALID_POINTER_ID

    init {
        max = steps
        progressDrawable = Track()
        thumb = Thumb()
        val side = look.dp(THUMB / 2 + 2)
        setPadding(side, 0, side, 0)
        isFocusable = true
        setOnSeekBarChangeListener(this)
    }

    /** Whether [x], in this view, is on the thumb or close enough to be meant for it. */
    fun isOnThumb(x: Float): Boolean {
        val centre = paddingLeft + (width - paddingLeft - paddingRight) * progress / max.toFloat()
        return x in centre - look.dp(SettingsLook.TOUCH / 2)..centre + look.dp(SettingsLook.TOUCH / 2)
    }

    /**
     * The platform's bar follows whichever finger comes first in the event. When the one that moved it lifts, it would jump
     * to a thumb that only rests on the screen, so it gets to see no more than that one finger.
     */
    @SuppressLint("ClickableViewAccessibility") // still the platform's bar, clicks included
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val masked = event.actionMasked
        if (masked == MotionEvent.ACTION_CANCEL) return super.onTouchEvent(event)
        if (masked == MotionEvent.ACTION_DOWN) finger = event.getPointerId(0)
        val i = event.findPointerIndex(finger)
        if (i < 0) return true
        val action = when {
            masked == MotionEvent.ACTION_DOWN || masked == MotionEvent.ACTION_UP -> masked
            masked == MotionEvent.ACTION_POINTER_UP && event.actionIndex == i -> MotionEvent.ACTION_UP
            else -> MotionEvent.ACTION_MOVE
        }
        if (action == MotionEvent.ACTION_UP) finger = MotionEvent.INVALID_POINTER_ID
        val own = MotionEvent.obtain(event.downTime, event.eventTime, action, event.getX(i), event.getY(i), event.metaState)
        return super.onTouchEvent(own).also { own.recycle() }
    }

    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
        if (fromUser) onSlide(value, !tracking)
    }
    override fun onStartTrackingTouch(bar: SeekBar) { tracking = true }
    override fun onStopTrackingTouch(bar: SeekBar) {
        tracking = false
        onSlide(progress, true)
    }

    private inner class Track : SettingsDrawable() {
        override fun draw(canvas: Canvas) {
            val width = bounds.width().toFloat()
            val y = bounds.exactCenterY()
            val half = look.px(3f)
            canvas.fill(0f, y - half, width, y + half, 0xFF0C0E15.toInt())
            canvas.fill(0f, y - half, width * progress / max, y + half, 0xFF5264B8.toInt())
            if (max > 12) return // ticks are for sliders whose steps can be told apart
            val tick = look.px(1f)
            for (i in 0..max) {
                val x = width * i / max
                canvas.fill(x - tick, y + half * 2, x + tick, y + half * 3, 0xFF4A5375.toInt())
            }
        }
    }

    private inner class Thumb : SettingsDrawable() {
        override fun getIntrinsicWidth() = look.dp(THUMB)
        override fun getIntrinsicHeight() = look.dp(28)
        override fun draw(canvas: Canvas) {
            val b = bounds
            val edge = look.px(2f)
            val fill = if (has(state_pressed)) SettingsLook.BRIGHT else 0xFFAAB6EC.toInt()
            canvas.fill(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), fill)
            canvas.fill(b.left.toFloat(), b.bottom - edge, b.right.toFloat(), b.bottom.toFloat(), 0xFF5F6CA8.toInt())
        }
    }

    private companion object { const val THUMB = 16 }
}

/** A labelled on/off row. State, clicks and accessibility are the framework's; [onToggle] hears only the user. */
@SuppressLint("ViewConstructor")
internal class SettingsSwitch(look: SettingsLook, label: String, icon: Drawable? = null, onToggle: (Boolean) -> Unit) :
    CompoundButton(look.context, null, 0) {
    init {
        look.style(this, 14f, SettingsLook.INK, bold = true)
        setTextColor(LABELS)
        text = label
        isAllCaps = true
        look.shrinkToFit(this, lines = 2)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        setPadding(look.dp(if (icon == null) 12 else 6), 0, look.dp(8), 0)
        compoundDrawablePadding = look.dp(6)
        setCompoundDrawables(icon, null, SettingsSwitchMark(look), null)
        background = SettingsSlab(look, showsOn = false)
        setOnClickListener { onToggle(isChecked) }
    }

    private companion object {
        val LABELS = ColorStateList(
            arrayOf(intArrayOf(state_checked), intArrayOf()),
            intArrayOf(SettingsLook.INK, 0xFF6F7AA3.toInt()),
        )
    }
}

/** Techmino's selector: one slab whose left half steps back and whose right half steps on, stopping at either end. */
@SuppressLint("ViewConstructor")
internal class SettingsStepper<T>(
    look: SettingsLook, name: String, private val choices: List<T>, private val show: (T) -> String, private val onPick: (T) -> Unit,
) : FrameLayout(look.context) {
    private val previous = look.button("<") { step(-1) }
    private val next = look.button(">") { step(1) }
    private val value = look.label("", 15f, SettingsLook.BRIGHT)

    var choice: T = choices.first()
        set(picked) {
            field = picked
            value.text = show(picked)
            previous.isEnabled = picked != choices.first()
            next.isEnabled = picked != choices.last()
            previous.setTextColor(if (previous.isEnabled) SettingsLook.INK else FADED)
            next.setTextColor(if (next.isEnabled) SettingsLook.INK else FADED)
        }

    init {
        previous.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        next.gravity = Gravity.CENTER_VERTICAL or Gravity.END
        for (half in listOf(previous, next)) half.setPadding(look.dp(14), 0, look.dp(14), 0)
        previous.contentDescription = "$name: previous"
        next.contentDescription = "$name: next"
        addView(look.row(previous, next, gap = 0))
        addView(value, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        layoutParams = LayoutParams(MATCH_PARENT, look.dp(SettingsLook.TOUCH))
        choice = choices.first()
    }

    private fun step(by: Int) {
        val to = choices.indexOf(choice) + by
        if (to !in choices.indices) return // accessibility services can click a button that is disabled
        choice = choices[to]
        onPick(choice)
    }

    private companion object { val FADED = 0xFF464F6E.toInt() }
}
