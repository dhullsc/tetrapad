// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.vk

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import io.github.tetrapad.input.GameAction
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The in-game controls. Full-screen, transparent; only claims touches that land on a key, the rest reach the WebView below.
 *
 * Latency comes first: a touch goes from [onTouchEvent] to [onKey] on the spot, and drawing follows on the next frame.
 * Nothing on either path allocates, and frames are only asked for while something moves.
 */
class TouchControlsView(context: Context) : View(context) {
    /** Called on the UI thread, synchronously from the touch event. */
    var onKey: ((action: GameAction, down: Boolean) -> Unit)? = null

    private var config = ControlsConfig()
    private val space = VkSpace()
    private val renderer = VkRenderer(context)
    private val feedback = KeyFeedback(context)
    private val sink = object : VkModel.Sink {
        override fun pressKey(id: Int) = send(actions[id - 1], true)
        override fun releaseKey(id: Int) = send(actions[id - 1], false)
    }
    private var model = VkModel(config.org, config.tuning, sink)

    /** What each key does. Only changes in [restore], when nothing is held, so that a release always matches its press. */
    private val actions = arrayOfNulls<GameAction>(ControlsConfig.KEY_COUNT)

    /** Techmino's restart and pause, with menuPos 'left'. */
    private val widgets = arrayOf(Widget(120f, GameAction.RETRY), Widget(190f, GameAction.EXIT))

    private val points = FloatArray(2 * MAX_FINGERS)

    private var shown = false
    private var fade = 0f

    private var topInset = 0f
    private var widgetY = WIDGET_Y

    private var touchTime = 0L

    /** When the touch being handled happened, else now. A key event stamped with this stays true to the finger even if a frame ran late. */
    val eventTime: Long get() = if (touchTime != 0L) touchTime else SystemClock.uptimeMillis()

    private val choreographer = Choreographer.getInstance()
    private var animating = false
    private var lastFrame = 0L
    private val nextFrame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            animating = advance(if (lastFrame == 0L) 0f else (frameTimeNanos - lastFrame) / 1e9f)
            lastFrame = if (animating) frameTimeNanos else 0L
            if (animating) choreographer.postFrameCallback(this)
            invalidate()
        }
    }

    init {
        visibility = INVISIBLE
    }

    /** Also to be called after changing the same [config] in place. */
    fun applyConfig(config: ControlsConfig) {
        releaseAll()
        this.config = config
        model = VkModel(config.org, config.tuning, sink)
        restore()
        if (isAttachedToWindow) feedback.configure(config.vib, config.sfx)
    }

    /** Fade in/out. Touches count from the start of the fade in; hiding releases every held key first and then ignores them. */
    fun setControlsVisible(visible: Boolean) {
        if (visible == shown) return
        releaseAll()
        shown = visible
        if (visible) {
            visibility = VISIBLE
            restore()
        } else {
            excludeSystemGestures()
            wake()
        }
    }

    /** Multiplayer hides the small Retry button and shows Chat instead. */
    fun setMultiplayer(multi: Boolean) {
        val action = if (multi) GameAction.CHAT else GameAction.RETRY
        val widget = widgets[0]
        if (widget.action == action) return
        release(widget)
        widget.action = action
        wake()
    }

    /** TETR.IO is showing a banner this many pixels high along the top edge. Whatever would lie on it rests below it instead. */
    fun setTopInset(pixels: Float) {
        if (pixels == topInset) return
        val reach = space.toY(max(pixels, topInset))
        topInset = pixels
        if (config.org.any { it.ava && it.y - it.r < reach }) return restore()
        // No key has to move, so whatever is held can stay held.
        placeWidgets()
        excludeSystemGestures()
        wake()
    }

    fun releaseAll() {
        model.releaseAll()
        for (widget in widgets) release(widget)
    }

    /** A held key has no click to perform, so there is nothing for performClick. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!shown) return false
        touchTime = event.eventTime
        val handled = handleTouch(event)
        touchTime = 0L
        return handled
    }

    private fun handleTouch(event: MotionEvent): Boolean {
        val finger = event.actionIndex
        val x = space.toX(event.getX(finger))
        val y = space.toY(event.getY(finger))
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!touchDown(x, y)) return false
                requestUnbufferedDispatch(event)
            }
            MotionEvent.ACTION_POINTER_DOWN -> touchDown(x, y)
            MotionEvent.ACTION_MOVE -> sweep(event, lifted = -1)
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                touchUp(x, y)
                sweep(event, lifted = finger)
            }
            MotionEvent.ACTION_CANCEL -> releaseAll()
        }
        return true
    }

    private fun touchDown(x: Float, y: Float): Boolean {
        val widget = widgetAt(x, y) ?: return model.touchDown(x, y) != 0 || isNearMiss(x, y)
        widget.isDown = true
        send(widget.action, true)
        return true
    }

    private fun touchUp(x: Float, y: Float) {
        val widget = widgetAt(x, y)
        if (widget != null) release(widget) else model.touchUp(x, y)
    }

    /** A thumb that lands just beside a key must not tap what the page has there, which could be an ad. The banner itself stays free. */
    private fun isNearMiss(x: Float, y: Float): Boolean {
        if (y < bannerEdge()) return false
        for (key in model.keys) if (key.ava && hypot(x - key.x, y - key.y) < key.r * 1.6f) return true
        for (widget in widgets) {
            val area = widget.area
            if (x > area.left - WIDGET_HALF && x < area.right + WIDGET_HALF && y < area.bottom + WIDGET_HALF) return true
        }
        return false
    }

    private fun widgetAt(x: Float, y: Float): Widget? {
        for (widget in widgets) if (widget.area.contains(x, y)) return widget.takeUnless { isForKey(it, x, y) }
        return null
    }

    /** A layout can put keys under a widget. Then the nearer one takes the touch, and next to the drawn widget always the key. */
    private fun isForKey(widget: Widget, x: Float, y: Float): Boolean {
        val id = model.on(x, y)
        if (id == 0) return false
        val key = model.keys[id - 1]
        val beside = max(abs(x - widget.x), abs(y - widgetY)) > WIDGET_HALF
        return beside || hypot(x - key.x, y - key.y) < hypot(x - widget.x, y - widgetY)
    }

    /** Releases every key that no finger is on any more, however it left. [lifted] is the index of a finger on its way up. */
    private fun sweep(event: MotionEvent, lifted: Int) {
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i == lifted) continue
            points[2 * count] = space.toX(event.getX(i))
            points[2 * count + 1] = space.toY(event.getY(i))
            count++
        }
        model.touchMove(points, count)
        for (widget in widgets) if (!isTouched(widget, count)) release(widget)
    }

    /** Whether one of the first [count] [points] is on [widget], rather than on a key that reaches into its area. */
    private fun isTouched(widget: Widget, count: Int): Boolean {
        for (i in 0 until count) if (widgetAt(points[2 * i], points[2 * i + 1]) === widget) return true
        return false
    }

    private fun release(widget: Widget) {
        if (!widget.isDown) return
        widget.isDown = false
        send(widget.action, false)
    }

    private fun send(action: GameAction?, down: Boolean) {
        if (action == null) return
        onKey?.invoke(action, down)
        if (down) feedback.press()
        wake()
    }

    /** Techmino's VK.restore, run before each game: every key released and back in its place. */
    private fun restore() {
        releaseAll()
        for (id in 1..actions.size) actions[id - 1] = config.actionFor(id)
        model.restore({ actions[it - 1] != null }, { space.spreadShift(it, config.spread) }, top = bannerEdge())
        placeWidgets()
        excludeSystemGestures()
        wake()
    }

    /** The lower edge of the banner, or no limit without one: keys may stick out over the top of the screen, as in Techmino. */
    private fun bannerEdge() = if (topInset > 0f) space.toY(topInset) else Float.NEGATIVE_INFINITY

    /** The touch areas meet halfway between the widgets and grow outwards and down from there to at least 48dp. */
    private fun placeWidgets() {
        widgetY = max(WIDGET_Y, bannerEdge() + WIDGET_HALF)
        for (widget in widgets) widget.x = widget.homeX + space.spreadShift(widget.homeX, config.spread)
        val (left, right) = widgets
        val minimum = 48f * resources.displayMetrics.density / space.k
        val middle = (left.x + right.x) / 2
        val top = max(space.toY(0f), widgetY - WIDGET_HALF)
        val bottom = max(widgetY + WIDGET_HALF, top + minimum)
        left.area.set(min(left.x - WIDGET_HALF, middle - minimum), top, middle, bottom)
        right.area.set(middle, top, max(right.x + WIDGET_HALF, middle + minimum), bottom)
    }

    private fun excludeSystemGestures() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        systemGestureExclusionRects = if (!shown) emptyList() else buildList {
            for (key in model.keys) if (key.ava) add(px(key.x - key.r, key.y - key.r, key.x + key.r, key.y + key.r))
            for (widget in widgets) add(px(widget.area.left, widget.area.top, widget.area.right, widget.area.bottom))
        }
    }

    private fun px(left: Float, top: Float, right: Float, bottom: Float) =
        Rect(space.pxX(left).toInt(), space.pxY(top).toInt(), space.pxX(right).toInt(), space.pxY(bottom).toInt())

    private fun wake() {
        if (animating) return
        animating = true
        choreographer.postFrameCallback(nextFrame)
    }

    /** Moves every animation on by [dt] seconds. Returns true while there is more to come. */
    private fun advance(dt: Float): Boolean {
        var moving = model.update(dt)
        for (widget in widgets) moving = widget.update(dt) || moving
        fade = if (shown) min(fade + dt / FADE_SECONDS, 1f) else max(fade - dt / FADE_SECONDS, 0f)
        if (!shown && fade == 0f) visibility = INVISIBLE
        return moving || fade != if (shown) 1f else 0f
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(space.ox, space.oy)
        canvas.scale(space.k, space.k)
        val keys = model.keys
        for (i in keys.indices) renderer.draw(canvas, i + 1, keys[i], config, fade)
        for (widget in widgets) renderer.drawWidget(canvas, widget.action, widget.x, widgetY, widget.atv / 4f, config.alpha * fade)
        canvas.restore()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        space.resize(w, h)
        restore()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        feedback.configure(config.vib, config.sfx)
    }

    override fun onDetachedFromWindow() {
        releaseAll()
        feedback.close()
        super.onDetachedFromWindow()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) releaseAll()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        releaseAll()
    }

    /** One of the two small keys of scenes/game.lua. */
    private class Widget(val homeX: Float, var action: GameAction) {
        /** 60 units is 34dp on a phone, so the part that takes touches is larger than the part that is drawn. */
        val area = RectF()
        var x = homeX
        var isDown = false
        /** Techmino's "activating time", 0..4: how far the key looks pressed. */
        var atv = 0f

        /** Returns true while it still has some way to go. */
        fun update(dt: Float): Boolean {
            atv = if (isDown) min(atv + dt * 60f, 4f) else max(atv - dt * 30f, 0f)
            return atv != if (isDown) 4f else 0f
        }
    }

    private companion object {
        /** Pointer ids are 0..31. */
        const val MAX_FINGERS = 32
        const val FADE_SECONDS = .15f
        const val WIDGET_Y = 25f
        const val WIDGET_HALF = 30f
    }
}
