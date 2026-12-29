package io.github.tetrapad.ui

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.view.View
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VkRenderer
import io.github.tetrapad.vk.VkSpace

/** The whole screen in miniature: the game's board and the keys exactly where and how they will show. */
@SuppressLint("ViewConstructor")
internal class SettingsPreview(look: SettingsLook, private val config: ControlsConfig, private val renderer: VkRenderer) : View(look.context) {
    /** Width / height of the real screen, and the room there is for its miniature. */
    var aspect = 16f / 9f
    var maxHeight = Int.MAX_VALUE

    private val space = VkSpace()
    private val board = LayoutBoard(look)

    init {
        background = SettingsSlab(look, SettingsSlab.Tone.SECTION)
        contentDescription = "Preview of the touch controls"
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = (width / aspect).toInt()
        if (height <= maxHeight) setMeasuredDimension(width, height)
        else setMeasuredDimension((maxHeight * aspect).toInt(), maxHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = space.resize(w, h)

    override fun onDraw(canvas: Canvas) {
        board.draw(canvas, width.toFloat(), height.toFloat())
        canvas.save()
        canvas.translate(space.ox, space.oy)
        canvas.scale(space.k, space.k)
        for (id in 1..config.org.size) if (config.shows(id)) {
            val key = config.org[id - 1]
            renderer.drawPreview(canvas, id, key, config, highlight = false, x = key.x + space.spreadShift(key.x, config.spread))
        }
        canvas.restore()
    }
}
