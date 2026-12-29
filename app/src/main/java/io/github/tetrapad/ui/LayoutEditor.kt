// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.ui

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VkRenderer
import io.github.tetrapad.vk.VkSpace
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sin

/**
 * scenes/setting_touch.lua. The keys are drawn on the full screen, exactly where they are in the game; the widgets sit in
 * the middle, which the keys leave free, and step back while a key is moved or resized so that the board shows.
 */
@SuppressLint("ViewConstructor")
internal class LayoutEditor(
    private val look: SettingsLook, private val config: ControlsConfig, private val renderer: VkRenderer, private val host: Host,
) : FrameLayout(look.context) {
    interface Host {
        fun changed()
        fun options()
        fun back()
        fun save(slot: Int)
        /** Returns false if there is nothing in the slot. */
        fun load(slot: Int): Boolean
    }

    private val space = VkSpace()
    private val model = LayoutModel(config, space)
    private val board = LayoutBoard(look)
    /** The user's look, but never too faint to work with. */
    private val drawn = ControlsConfig()
    private val gridPaint = Paint()

    private val caption = look.label("", 14f, SettingsLook.INK).apply { gravity = Gravity.CENTER }
    private val size = SettingsSeek(look, 19) { v, settled ->
        model.size = v
        showSelection()
        for (row in rows) stepBack(row, !settled)
        if (settled) {
            guardEdges()
            host.changed()
        }
    }.apply { contentDescription = "Size" }
    private val snap = SettingsStepper(look, "Snap to grid", listOf(1, 10, 20, 40, 60, 80), { "Snap $it" }) {
        model.snap = it
        invalidate()
    }
    private val note = look.label("", 18f, SettingsLook.BRIGHT).apply {
        gravity = Gravity.CENTER
        background = SettingsSlab(look)
        setPadding(look.dp(20), look.dp(8), look.dp(20), look.dp(8))
        alpha = 0f
    }
    private val rows: List<View> = listOf(
        look.row(look.button("Back", host::back), look.button("Options", host::options), look.button("Shape", ::nextShape)),
        look.row(look.button("Default", ::nextPreset), snap),
        look.row(
            look.button("Save 1") { save(1) }, look.button("Load 1") { load(1) },
            look.button("Save 2") { save(2) }, look.button("Load 2") { load(2) }, gap = 4,
        ),
    )
    private val widgets = look.column(
        *rows.toTypedArray(), caption,
        size.apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, look.dp(SettingsLook.TOUCH)) },
    )

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var finger = MotionEvent.INVALID_POINTER_ID
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    /** The finger landed on a widget with a key underneath: a tap is meant for the widget, a drag for the key. */
    private var contested = false

    init {
        setBackgroundColor(SettingsLook.PAGE)
        setWillNotDraw(false)
        isMotionEventSplittingEnabled = false // one finger edits at a time
        addView(widgets, LayoutParams(0, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.TOP))
        addView(note, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = look.dp(12) })
    }

    fun enter() {
        model.enter()
        dragging = false
        widgets.alpha = 1f
        layoutChanged()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        space.resize(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec))
        // Between the two clusters of the default layout, and below the row of small keys that preset 5 puts at the top.
        widgets.layoutParams.width = (480 * space.k).toInt().minus(look.dp(8)).coerceIn(look.dp(228), look.dp(320))
        (widgets.layoutParams as LayoutParams).topMargin = (space.oy + 84 * space.k).toInt()
        super.onMeasure(widthSpec, heightSpec)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        guardEdges()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        board.draw(canvas, width.toFloat(), height.toFloat())
        canvas.save()
        canvas.translate(space.ox, space.oy)
        canvas.scale(space.k, space.k)
        drawKeys(canvas, blink = now % 260 < 130)
        if (model.snap >= 10) drawGrid(canvas, alpha = (sin(now / 250.0) * .1 + .1).toFloat())
        canvas.restore()
        if (model.selected != 0 || model.snap >= 10) postInvalidateOnAnimation()
    }

    private fun drawKeys(canvas: Canvas, blink: Boolean) {
        drawn.skin = config.skin
        drawn.icon = config.icon
        drawn.alpha = maxOf(config.alpha, .3f)
        for (id in 1..config.org.size) {
            if (!config.shows(id)) continue
            val selected = id == model.selected
            val held = if (selected) model.held else null
            val key = held ?: config.org[id - 1]
            renderer.drawPreview(canvas, id, key, drawn, highlight = selected && blink, x = held?.x ?: model.shownX(key))
        }
    }

    /** The lines go through the spots where a key can land, so they are spread the way the keys are. */
    private fun drawGrid(canvas: Canvas, alpha: Float) {
        gridPaint.color = Color.argb((alpha * 255).toInt(), 255, 255, 255)
        gridPaint.strokeWidth = 3f
        val marginX = space.ox / space.k
        val marginY = space.oy / space.k
        val unit = model.snap
        val hidden = space.spreadShift(VkSpace.W, config.spread)
        var x = ceil((hidden - marginX) / unit) * unit
        while (x <= VkSpace.W + marginX - hidden) {
            val shown = x + space.spreadShift(x, config.spread)
            canvas.drawLine(shown, -marginY, shown, VkSpace.H + marginY, gridPaint)
            x += unit
        }
        var y = ceil(-marginY / unit) * unit
        while (y <= VkSpace.H + marginY) {
            canvas.drawLine(-marginX, y, VkSpace.W + marginX, y, gridPaint)
            y += unit
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val onKey = model.keyAt(space.toX(event.x), space.toY(event.y)) != 0
                val widget = widgetAt(event.x, event.y)
                downX = event.x
                downY = event.y
                finger = event.getPointerId(0)
                contested = onKey && widget != null && !(widget === size && size.isOnThumb(event.x - positionOf(size).left))
                return onKey && widget == null
            }
            MotionEvent.ACTION_MOVE -> if (contested && event.isPastSlop()) {
                contested = false
                model.grab(space.toX(downX), space.toY(downY))
                follow(event)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(event.actionIndex) == finger) contested = false
        }
        return false
    }

    /** While a widget is only maybe meant, it must hold back until the finger has decided. */
    override fun shouldDelayChildPressedState() = contested

    @SuppressLint("ClickableViewAccessibility") // there is nothing here to click: keys are dragged, widgets are views
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (model.keyAt(space.toX(event.x), space.toY(event.y)) != 0) stepBack(widgets, true)
                model.grab(space.toX(event.x), space.toY(event.y))
                showSelection()
            }
            MotionEvent.ACTION_MOVE -> follow(event)
            MotionEvent.ACTION_UP -> {
                follow(event)
                release(keep = true)
            }
            MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(event.actionIndex) == finger) release(keep = true)
            MotionEvent.ACTION_CANCEL -> release(keep = false)
        }
        return true
    }

    private fun MotionEvent.isPastSlop(): Boolean {
        val i = findPointerIndex(finger)
        return i >= 0 && hypot(getX(i) - downX, getY(i) - downY) > slop
    }

    private fun follow(event: MotionEvent) {
        val i = event.findPointerIndex(finger)
        if (i < 0 || model.held == null) return
        val x = event.getX(i)
        val y = event.getY(i)
        if (!dragging) {
            if (!event.isPastSlop()) return
            dragging = true
            showSelection()
            stepBack(widgets, true)
            // The key sets off from where it is, so it trails the finger by the slop and by no more, however fast that was.
            val part = slop / hypot(x - downX, y - downY)
            model.grip(space.toX(downX + (x - downX) * part), space.toY(downY + (y - downY) * part))
        }
        model.drag(space.toX(x), space.toY(y))
        invalidate()
    }

    private fun release(keep: Boolean) {
        dragging = false
        stepBack(widgets, false)
        if (model.held == null) return
        if (keep) model.drop() else model.cancel()
        layoutChanged()
        if (keep) host.changed()
    }

    private fun stepBack(view: View, away: Boolean) {
        view.animate().alpha(if (away) .1f else 1f).setDuration(120)
    }

    private fun widgetAt(x: Float, y: Float): View? = clickables(widgets).firstOrNull { positionOf(it).contains(x.toInt(), y.toInt()) }

    private fun clickables(view: View): List<View> = when {
        view.visibility != VISIBLE -> emptyList()
        view is ViewGroup -> (0 until view.childCount).flatMap { clickables(view.getChildAt(it)) }
        view === size || view.isClickable -> listOf(view)
        else -> emptyList()
    }

    private fun positionOf(view: View) = Rect(0, 0, view.width, view.height).also { offsetDescendantRectToMyCoords(view, it) }

    private fun nextPreset() {
        say("[ ${model.nextPreset()} ]")
        layoutChanged()
        host.changed()
    }

    private fun nextShape() {
        config.skin = config.skin % 5 + 1
        layoutChanged()
        host.changed()
    }

    private fun save(slot: Int) {
        host.save(slot)
        say("Saved $slot")
    }

    private fun load(slot: Int) {
        if (!host.load(slot)) return say("Nothing saved in $slot")
        say("Loaded $slot")
        model.reloaded()
        layoutChanged()
        host.changed()
    }

    private fun say(text: String) {
        note.text = text
        note.animate().cancel()
        note.alpha = 1f
        note.animate().alpha(0f).setStartDelay(900).setDuration(250)
    }

    private fun layoutChanged() {
        showSelection()
        guardEdges()
        invalidate()
    }

    private fun showSelection() {
        val id = model.selected
        size.visibility = if (id == 0) INVISIBLE else VISIBLE
        size.progress = model.size
        caption.text = if (id == 0) "Drag a button to move it" else "${config.keyName(id)}: size ${model.size}"
        invalidate()
    }

    /** Keys at the screen edge must not set off the system's back gesture when they are picked up. */
    private fun guardEdges() {
        val rects = (1..config.org.size).filter(config::shows).map { id ->
            val key = config.org[id - 1]
            val x = space.pxX(model.shownX(key))
            val y = space.pxY(key.y)
            val r = key.r * space.k
            Rect((x - r).toInt(), (y - r).toInt(), (x + r).toInt(), (y + r).toInt())
        }
        ViewCompat.setSystemGestureExclusionRects(this, rects)
    }
}
