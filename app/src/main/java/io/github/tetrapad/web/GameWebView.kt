package io.github.tetrapad.web

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.webkit.WebView
import io.github.tetrapad.input.KeyStroke

/** A WebView that behaves like a game screen rather than a browser. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
internal class GameWebView(context: Context) : WebView(context) {
    /** While playing, a long press is just a resting finger: no text selection and no vibration. */
    var ignoreLongPress = false

    /** When the page itself was last touched, in uptime. The on-screen keys are not part of it. */
    var lastTouch = 0L
        private set

    init {
        setBackgroundColor(Color.BLACK)
        overScrollMode = OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        isFocusableInTouchMode = true
        // Not waived in the background, so a short trip to another app doesn't cost the connection to the match.
        setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, false)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            textZoom = 100
            setSupportZoom(false)
            allowFileAccess = false
            allowContentAccess = false
            // With a hardware keyboard attached, focusing the WebView would otherwise focus the first text field or link in the page.
            setNeedInitialFocus(false)
            // Sends window.open and target=_blank to onCreateWindow. Without it they load right here, over the game.
            setSupportMultipleWindows(true)
        }
    }

    /**
     * The scan code is what the page sees as `event.code`. One call is one real key transition:
     * TETR.IO does its own auto-repeat, so a held key is a single "down".
     */
    fun sendKey(down: Boolean, stroke: KeyStroke, downTime: Long, eventTime: Long) {
        val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        dispatchKeyEvent(
            KeyEvent(
                downTime, eventTime, action, stroke.keyCode, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, stroke.scanCode, 0, InputDevice.SOURCE_KEYBOARD,
            ),
        )
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        lastTouch = event.eventTime
        return super.dispatchTouchEvent(event)
    }

    override fun performLongClick(): Boolean = ignoreLongPress || super.performLongClick()

    /** WebView moves Android's focus itself when the page leaves an arrow or Tab key unhandled. There is nowhere else to go. */
    override fun focusSearch(direction: Int): View = this

    /** The activity already gives the page its safe areas and makes room for the keyboard; WebView would do both a second time. */
    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets = insets
}
