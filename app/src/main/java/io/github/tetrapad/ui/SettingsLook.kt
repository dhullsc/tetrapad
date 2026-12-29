package io.github.tetrapad.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/**
 * Colours, type and basic parts of the settings pages: flat indigo-grey slabs with a lit top edge and uppercase condensed
 * labels, so the pages sit quietly beside TETR.IO's own menus.
 */
internal class SettingsLook(val context: Context) {
    private val density = context.resources.displayMetrics.density
    private val systemFontScale = context.resources.configuration.fontScale
    /** Large system fonts are followed only as far as the fixed-height rows can hold them. */
    private val fontScale = systemFontScale.coerceIn(.9f, 1.2f)

    /** False once the display or font size was changed: every size on the pages was worked out for the old one. */
    fun isCurrent(): Boolean =
        density == context.resources.displayMetrics.density && systemFontScale == context.resources.configuration.fontScale

    fun dp(v: Int): Int = (v * density + .5f).toInt()
    fun px(v: Float): Float = v * density

    /** An uppercase condensed label. */
    fun label(text: String, size: Float = 14f, color: Int = INK, bold: Boolean = true) = TextView(context).also {
        style(it, size, color, bold)
        it.text = text
        it.isAllCaps = true
    }

    /** A sentence under a control, in normal case because it is there to be read. */
    fun hint(text: String = "") = TextView(context).also {
        style(it, 13f, DIM, bold = false)
        it.text = text
        it.setLineSpacing(0f, 1.12f)
    }

    fun style(view: TextView, size: Float, color: Int, bold: Boolean) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * density * fontScale)
        view.setTextColor(color)
        view.typeface = if (bold) BOLD else REGULAR
        view.includeFontPadding = false
        view.textLocale = Locale.ENGLISH // the capitals of "Size" have no dotted I, whatever the phone is set to
        view.letterSpacing = if (bold) .03f else .01f
    }

    /** A slab that can be pressed. The style-less constructor keeps the system theme's button look out. */
    fun button(text: String, onClick: () -> Unit) = Button(context, null, 0).also {
        style(it, 15f, INK, bold = true)
        it.text = text
        it.isAllCaps = true
        it.gravity = Gravity.CENTER
        it.setPadding(dp(4), 0, dp(4), 0)
        shrinkToFit(it, lines = 1)
        it.setTextColor(LABELS)
        it.background = SettingsSlab(this)
        it.setOnClickListener { onClick() }
    }

    /** Rather smaller than cut off: "Save 1" must not lose its number, however wide the system's font runs. */
    fun shrinkToFit(view: TextView, lines: Int) {
        view.text = view.text.toString().uppercase() // Android 8.0 measures what was set, not the capitals it draws
        view.maxLines = lines
        view.setAutoSizeTextTypeUniformWithConfiguration(dp(9), view.textSize.toInt(), 1, TypedValue.COMPLEX_UNIT_PX)
    }

    fun column(vararg views: View, gap: Int = 6) = LinearLayout(context).also {
        it.orientation = LinearLayout.VERTICAL
        for ((i, view) in views.withIndex()) {
            val height = view.layoutParams?.height ?: WRAP_CONTENT
            it.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, height).apply { if (i > 0) topMargin = dp(gap) })
        }
    }

    /** Equal cells side by side, one touch target high. */
    fun row(vararg views: View, gap: Int = 6) = LinearLayout(context).also {
        it.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(TOUCH))
        for ((i, view) in views.withIndex()) {
            it.addView(view, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { if (i > 0) leftMargin = dp(gap) })
        }
    }

    companion object {
        /** Smallest touch target, dp. */
        const val TOUCH = 48

        val PAGE = 0xFF0E1018.toInt()
        val INK = 0xFFB0BBDE.toInt()
        val DIM = 0xFF8590B8.toInt()
        val BRIGHT = 0xFFE6EBFF.toInt()
        val ACCENT = 0xFF7C8DE0.toInt()
        val WARN = 0xFFE3B05C.toInt()

        val REGULAR: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
        val BOLD: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

        /** Text on a slab: bright while it is pressed, checked or selected. */
        private val LABELS = ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_checked),
                intArrayOf(android.R.attr.state_selected), intArrayOf(),
            ),
            intArrayOf(BRIGHT, BRIGHT, BRIGHT, INK),
        )
    }
}
