// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.ui

import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VKey
import io.github.tetrapad.vk.VkPresets
import io.github.tetrapad.vk.VkSpace
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * What scenes/setting_touch.lua does, without the drawing. Points are in [VkSpace] units as seen on screen. A key's stored
 * x leaves the spread out, so it is added on the way out ([shownX]) and taken off again when a dragged key lands.
 */
internal class LayoutModel(private val config: ControlsConfig, private val space: VkSpace) {
    var snap = 1

    /** 1-based id of the selected key, 0 = none. */
    var selected = 0
        private set

    /** Where the selected key is on screen while a finger moves it. Stored only by [drop], so a cancelled drag is undone. */
    var held: VKey? = null
        private set
    private var gripX = 0f
    private var gripY = 0f
    private var preset = 1

    /** How far the screen reaches beyond Techmino's box on each side. */
    private val marginX get() = space.ox / space.k
    private val marginY get() = space.oy / space.k

    /** The size slider, 0..19. */
    var size: Int
        get() = config.org.getOrNull(selected - 1)?.let { (it.r / 10 - 1).roundToInt() } ?: 0
        set(value) {
            config.org.getOrNull(selected - 1)?.r = (value + 1) * 10f
        }

    fun enter() {
        preset = 1
        deselect()
    }

    fun shownX(key: VKey): Float = key.x + space.spreadShift(key.x, config.spread)

    /** Id of the nearest key whose circle contains the point, or 0. */
    fun keyAt(x: Float, y: Float): Int {
        var nearest = 0
        var best = Float.MAX_VALUE
        for (id in 1..config.org.size) {
            if (!config.shows(id)) continue
            val key = config.org[id - 1]
            val dx = x - shownX(key)
            val dy = y - key.y
            val distance = dx * dx + dy * dy
            if (distance < key.r * key.r && distance < best) {
                nearest = id
                best = distance
            }
        }
        return nearest
    }

    /**
     * Finger down: takes hold of the key under it, or else of the one that is still selected. So a key can also be moved
     * from beside it, without a finger in the way.
     */
    fun grab(x: Float, y: Float) {
        val id = keyAt(x, y)
        if (id != 0) selected = id
        val key = config.org.getOrNull(selected - 1) ?: return
        held = VKey(true, shownX(key), key.y, key.r)
        grip(x, y)
    }

    /** From here on the held key keeps the distance it has to the finger now. */
    fun grip(x: Float, y: Float) {
        val key = held ?: return
        gripX = x - key.x
        gripY = y - key.y
    }

    /** Follows the finger. The centre stays on screen, so a key can always be picked up again. */
    fun drag(x: Float, y: Float) {
        val key = held ?: return
        key.x = (x - gripX).coerceIn(-marginX, VkSpace.W + marginX)
        key.y = (y - gripY).coerceIn(-marginY, VkSpace.H + marginY)
    }

    /** Finger up: the key lands on the snap grid. */
    fun drop() {
        val from = held ?: return
        val key = config.org[selected - 1]
        key.x = land(from.x)
        key.y = snapped(from.y, -marginY, VkSpace.H + marginY)
        held = null
    }

    fun cancel() {
        held = null
    }

    /** The "Default" button: each press applies the next of the five presets. Returns the one applied. */
    fun nextPreset(): Int {
        val applied = preset
        VkPresets.apply(applied, config.org)
        preset = applied % VkPresets.COUNT + 1
        deselect()
        return applied
    }

    /** After another layout was loaded: a key that is no longer shown cannot stay selected. */
    fun reloaded() {
        if (selected != 0 && !config.shows(selected)) deselect()
    }

    private fun deselect() {
        selected = 0
        held = null
    }

    /** Techmino's rounding, but never to a grid line beyond [min] or [max], where a small key would be out of reach. */
    private fun snapped(v: Float, min: Float, max: Float): Float {
        val nearest = floor(v / snap + .5f) * snap
        return if (nearest < min) nearest + snap else if (nearest > max) nearest - snap else nearest
    }

    /**
     * The stored x on the snap grid that shows up nearest to [shown]. A spread pulls the two halves of the layout apart,
     * and only a key in the exact middle can be shown in the gap between them.
     */
    private fun land(shown: Float): Float {
        val shift = space.spreadShift(VkSpace.W, config.spread)
        val min = shift - marginX
        val max = VkSpace.W + marginX - shift
        if (shift == 0f) return snapped(shown, min, max)
        val middle = VkSpace.W / 2
        val left = minOf(snapped(shown + shift, min, max), (ceil(middle / snap) - 1) * snap)
        val right = maxOf(snapped(shown - shift, min, max), (floor(middle / snap) + 1) * snap)
        val spots = if (middle % snap == 0f) listOf(middle, left, right) else listOf(left, right)
        return spots.minBy { abs(it + space.spreadShift(it, config.spread) - shown) }
    }
}
