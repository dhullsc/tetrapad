package io.github.tetrapad.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import io.github.tetrapad.R

/** Covers the screen while there is no game to show: it is still being fetched, or that failed. */
@SuppressLint("ViewConstructor")
class ErrorView(context: Context, onRetry: () -> Unit) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val title = text(size = 20f, color = Color.WHITE)
    private val reason = text(size = 15f, color = 0xFFB0B4BE.toInt())
    private val retry = Button(context).apply {
        setText(R.string.retry)
        minimumWidth = dp(160)
        setOnClickListener { onRetry() }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(48), dp(16), dp(48), dp(16))
        setBackgroundColor(Color.BLACK)
        isClickable = true // so touches don't reach what is underneath
        addView(title, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(reason, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        addView(retry, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20) })
    }

    /** Says so only if it takes a while. On a good connection the text would just flicker. */
    fun showConnecting() {
        title.setText(R.string.connecting)
        title.alpha = 0f
        title.animate().alpha(1f).setStartDelay(CONNECTING_DELAY_MS)
        reason.isVisible = false
        retry.isVisible = false
        isVisible = true
    }

    fun showError(text: String) {
        title.animate().cancel()
        title.alpha = 1f
        title.setText(R.string.error_title)
        reason.text = text
        reason.isVisible = true
        retry.isVisible = true
        isVisible = true
        retry.requestFocus() // for hardware keyboards; does nothing after a touch
    }

    fun hide() {
        title.animate().cancel()
        isVisible = false
    }

    private fun text(size: Float, color: Int) = TextView(context).apply {
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        maxWidth = dp(480)
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val CONNECTING_DELAY_MS = 800L
    }
}
