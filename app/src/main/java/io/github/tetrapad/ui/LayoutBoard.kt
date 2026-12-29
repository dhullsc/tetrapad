package io.github.tetrapad.ui

import android.graphics.Canvas
import android.graphics.Paint

/**
 * A neutral stand-in for the game behind the keys. TETR.IO sizes its board by the screen height, so the boxes are given
 * as fractions of that height: x from the centre of the screen, y from its top.
 */
internal class LayoutBoard(private val look: SettingsLook) {
    private val fill = Paint().apply { color = 0x12B0BBDE }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x50B0BBDE
        style = Paint.Style.STROKE
    }
    private val name = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x70B0BBDE
        typeface = SettingsLook.BOLD
        textAlign = Paint.Align.CENTER
    }

    fun draw(canvas: Canvas, width: Float, height: Float) {
        line.strokeWidth = maxOf(look.px(.75f), height * .0035f)
        name.textSize = height * .032f
        canvas.box(width, height, -.162f, .162f, .182f, .822f, null)
        canvas.box(width, height, -.323f, -.162f, .182f, .305f, "HOLD")
        canvas.box(width, height, .188f, .352f, .182f, .691f, "NEXT")
    }

    private fun Canvas.box(width: Float, height: Float, left: Float, right: Float, top: Float, bottom: Float, title: String?) {
        val x1 = width / 2 + left * height
        val x2 = width / 2 + right * height
        drawRect(x1, top * height, x2, bottom * height, fill)
        drawRect(x1, top * height, x2, bottom * height, line)
        if (title != null) drawText(title, (x1 + x2) / 2, top * height + name.textSize * 1.3f, name)
    }
}
