package io.github.tetrapad.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VkRenderer

/**
 * Full-screen host for the settings page and the layout editor.
 * The activity adds it once, above everything, initially GONE.
 */
@SuppressLint("ViewConstructor")
class ControlsPanels(context: Context, private val config: ControlsConfig, private val store: ControlsStore) : FrameLayout(context) {
    /** Fired after any change, already saved, so the live controls and the page scale can update. */
    var onChanged: (() -> Unit)? = null
    var onClosed: (() -> Unit)? = null
    /**
     * Asks for one sample press while the vibration or the press-sound slider moves: a vibration of strength `vib` (1..6)
     * or a sound at volume `sfx` (above 0, up to 1). Only one of the two is ever set, the other is 0.
     */
    var onSample: ((vib: Int, sfx: Float) -> Unit)? = null
    /** Name of the key scheme detected in TETR.IO ("guideline", "wasd", "custom"), shown for information. */
    var keyScheme: String = "guideline"
        set(value) {
            field = value
            page?.keyScheme = value
        }
    val isOpen: Boolean get() = opened

    private var opened = false
    private var editing = false
    /** The preview and the editor are turning into each other. */
    private var zooming = false
    /** Built on first use: most sessions never open them. */
    private var page: SettingsPage? = null
    private var editor: LayoutEditor? = null
    private var look = SettingsLook(context)
    private val renderer by lazy { VkRenderer(context) }

    private val saver = ControlsSaver(SAVE_INTERVAL, SystemClock::uptimeMillis, object : ControlsSaver.Timer {
        override fun start(delay: Long, task: Runnable) { postDelayed(task, delay) }
        override fun cancel(task: Runnable) { removeCallbacks(task) }
    }) {
        store.save(config)
        onChanged?.invoke()
    }

    init {
        visibility = GONE
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            fit(insets)
            insets
        }
    }

    fun open() {
        if (opened) return
        opened = true
        editing = false
        if (!look.isCurrent()) startOver()
        editor?.visibility = GONE
        val page = page ?: newPage().also { page = it }
        page.visibility = VISIBLE
        page.refresh()
        page.scrollToTop()
        ViewCompat.getRootWindowInsets(this)?.let(::fit)
        animate().cancel()
        alpha = 0f
        visibility = VISIBLE
        animate().alpha(1f).setDuration(FADE).withEndAction(null)
    }

    /** The activity lives through a change of display or font size, but the pages are built for one. */
    private fun startOver() {
        removeAllViews()
        page = null
        editor = null
        look = SettingsLook(context)
    }

    /** Back press: editor -> settings -> closed. Returns true if it was handled. */
    fun back(): Boolean {
        if (!opened) return false
        if (editing) closeEditor() else close()
        return true
    }

    private fun close() {
        page?.let(::letGo)
        opened = false
        saver.flush()
        animate().alpha(0f).setDuration(FADE).withEndAction { visibility = GONE }
        onClosed?.invoke()
    }

    /** A finger that is still down must not go on changing things on a page that is leaving. */
    private fun letGo(view: View) {
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        view.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    /** While it fades out, the game below is already back in charge. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = opened && super.dispatchTouchEvent(event)

    /** The second tap of an impatient finger must not press whatever just moved under it. */
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = zooming

    /** What none of the children wants stops here instead of reaching the game below. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = true

    /** The app may be killed any time after it left the screen. */
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) saver.flush()
    }

    private fun fit(insets: WindowInsetsCompat) {
        val safe: Insets = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        page?.setPadding(safe.left, safe.top, safe.right, safe.bottom)
    }

    private fun newPage() = SettingsPage(look, config, renderer, object : SettingsPage.Host {
        override fun close() { back() }
        override fun editLayout() = openEditor()
        override fun changed(settled: Boolean) = saver.changed(settled)
        override fun sample(vib: Int, sfx: Float) { onSample?.invoke(vib, sfx) }
    }).also {
        it.keyScheme = keyScheme
        addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun newEditor() = LayoutEditor(look, config, renderer, object : LayoutEditor.Host {
        override fun changed() {
            saver.changed(settled = true)
            if (!editing) page?.refresh() // a last tap on "Default", say, takes effect when the editor is already closing
        }
        override fun options() { closeEditor(); page?.scrollToButtons() }
        override fun back() = closeEditor()
        override fun save(slot: Int) = store.saveSlot(slot, config)
        override fun load(slot: Int) = store.loadSlot(slot, config)
    }).also { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }

    /** The preview grows into the editor: both show the same screen, one small and one full size. */
    private fun openEditor() {
        if (editing || !opened) return
        editing = true
        page?.let(::letGo)
        val editor = editor ?: newEditor().also { editor = it }
        editor.enter()
        editor.visibility = VISIBLE
        val from = previewRect()
        editor.pivotX = 0f
        editor.pivotY = 0f
        editor.scaleX = from.width() / width.toFloat()
        editor.scaleY = from.height() / height.toFloat()
        editor.translationX = from.left.toFloat()
        editor.translationY = from.top.toFloat()
        zoom(editor, Rect(0, 0, width, height)) { page?.visibility = INVISIBLE }
    }

    private fun closeEditor() {
        val editor = editor ?: return
        if (!editing) return
        editing = false
        letGo(editor)
        page?.visibility = VISIBLE
        page?.refresh()
        zoom(editor, previewRect()) { editor.visibility = GONE }
    }

    private fun zoom(editor: View, to: Rect, done: () -> Unit) {
        zooming = true
        editor.animate().scaleX(to.width() / width.toFloat()).scaleY(to.height() / height.toFloat())
            .translationX(to.left.toFloat()).translationY(to.top.toFloat())
            .setDuration(ZOOM).setInterpolator(DecelerateInterpolator()).withEndAction {
                zooming = false
                done()
            }
    }

    private fun previewRect() = Rect().also { rect ->
        val preview = page?.preview ?: return@also
        rect.set(0, 0, preview.width, preview.height)
        offsetDescendantRectToMyCoords(preview, rect)
    }

    private companion object {
        const val SAVE_INTERVAL = 250L
        const val FADE = 120L
        const val ZOOM = 200L
    }
}
