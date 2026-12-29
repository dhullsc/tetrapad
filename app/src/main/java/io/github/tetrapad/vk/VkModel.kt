// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.vk

import kotlin.math.max
import kotlin.math.sqrt

/** In-game state of one key (Techmino `keys[i]`). */
class LiveKey {
    @JvmField var ava = false
    @JvmField var x = 0f
    @JvmField var y = 0f
    @JvmField var r = 0f
    @JvmField var isDown = false
    /** 10 at the moment of a press, back to 0 a sixth of a second later. Drives the ripple. */
    @JvmField var pressTime = 0f
}

/**
 * The logic of virtualKey.lua plus the touch handlers of scenes/game.lua. Key ids are 1-based, as in Techmino.
 *
 * A lift only releases the key under the lift point, so follow every [touchUp] (and every cancel) with a [touchMove]
 * of the fingers that remain: that frees a key whose finger left it without a move event in between.
 */
class VkModel(val org: List<VKey>, val tuning: VkTuning, private val sink: Sink) {
    interface Sink {
        /** Called again for a key that is already held: every touch is a press of its own. */
        fun pressKey(id: Int)
        /** Only ever called for a key that is held. */
        fun releaseKey(id: Int)
    }

    val keys: Array<LiveKey> = Array(org.size) { LiveKey() }

    /** Where each key rests during play: its place in the layout, moved by what [restore] was given. */
    private val restX = FloatArray(org.size)
    private val restY = FloatArray(org.size)

    /** Techmino VK.on: 1-based id of the nearest available key whose circle contains the point, or 0. */
    fun on(x: Float, y: Float): Int {
        var nearest = 0
        var dist = 1e10f
        for (id in 1..keys.size) {
            val key = keys[id - 1]
            if (!key.ava) continue
            val d = distSq(key, x, y)
            if (d < key.r * key.r && d < dist) {
                nearest = id
                dist = d
            }
        }
        return nearest
    }

    /**
     * Techmino VK.restore: reset live keys from the layout, releasing any still held. [shiftX] adds a horizontal offset per key.
     * Keys that reach above [top] rest just below it.
     */
    fun restore(available: (Int) -> Boolean = { true }, shiftX: (Float) -> Float = { 0f }, top: Float = Float.NEGATIVE_INFINITY) {
        releaseAll()
        for (id in 1..keys.size) {
            val home = org[id - 1]
            val key = keys[id - 1]
            restX[id - 1] = home.x + shiftX(home.x)
            restY[id - 1] = max(home.y, top + home.r)
            key.ava = home.ava && available(id)
            key.x = restX[id - 1]
            key.y = restY[id - 1]
            key.r = home.r
            key.pressTime = 0f
        }
    }

    /** game.lua touchDown. Returns the key id hit, or 0. */
    fun touchDown(x: Float, y: Float): Int {
        val id = on(x, y)
        if (id != 0) {
            sink.pressKey(id)
            touch(id, x, y)
        }
        return id
    }

    /** game.lua touchUp: releases the key under the lift point. */
    fun touchUp(x: Float, y: Float) {
        val id = on(x, y)
        if (id != 0) release(id)
    }

    /** game.lua touchMove: [points] is x0,y0,x1,y1... of every finger still down; [count] fingers. Releases the keys they left. */
    fun touchMove(points: FloatArray, count: Int) {
        for (id in 1..keys.size) {
            if (!isTouched(keys[id - 1], points, count)) release(id)
        }
    }

    fun releaseAll() {
        for (id in 1..keys.size) release(id)
    }

    /** VK.update: advances the press animation by [dt] seconds. Returns true if that changed anything, so a redraw is due. */
    fun update(dt: Float): Boolean {
        var changed = false
        for (key in keys) {
            if (key.pressTime > 0f) {
                key.pressTime = max(key.pressTime - dt * 60f, 0f)
                changed = true
            }
        }
        return changed
    }

    /** Techmino VK.touch, minus sound and haptics. */
    private fun touch(id: Int, x: Float, y: Float) {
        press(id)
        if (!tuning.track) return

        // Auto follow
        val key = keys[id - 1]
        val finger = tuning.touchWeight
        val current = 1f - tuning.currentWeight
        val origin = 1f - finger - current
        key.x = x * finger + key.x * current + restX[id - 1] * origin
        key.y = y * finger + key.y * current + restY[id - 1] * origin
        if (!tuning.dodge) return

        // Button collision. Techmino pushes hidden keys too.
        for (other in keys) {
            val depth = key.r + other.r - sqrt(distSq(key, other.x, other.y))
            if (depth > 0f) {
                val push = depth * other.r * 2.6e-5f
                other.x += (other.x - key.x) * push
                other.y += (other.y - key.y) * push
            }
        }
    }

    /** Techmino VK.press. */
    private fun press(id: Int) {
        keys[id - 1].isDown = true
        keys[id - 1].pressTime = 10f
    }

    /** Techmino VK.release, preceded by the player's releaseKey as in game.lua. Techmino calls the pair for keys that are up as well. */
    private fun release(id: Int) {
        val key = keys[id - 1]
        if (!key.isDown) return
        sink.releaseKey(id)
        key.isDown = false
    }

    private fun isTouched(key: LiveKey, points: FloatArray, count: Int): Boolean {
        for (i in 0 until count) {
            if (distSq(key, points[2 * i], points[2 * i + 1]) <= key.r * key.r) return true
        }
        return false
    }

    private fun distSq(key: LiveKey, x: Float, y: Float): Float {
        val dx = x - key.x
        val dy = y - key.y
        return dx * dx + dy * dy
    }
}
