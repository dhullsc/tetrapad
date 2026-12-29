package io.github.tetrapad.vk

import io.github.tetrapad.input.GameAction

/** One entry of Techmino's `VK_ORG`: where a key lives in the layout. Mutable because the editor drags it. */
class VKey(@JvmField var ava: Boolean, @JvmField var x: Float, @JvmField var y: Float, @JvmField var r: Float) {
    fun copy() = VKey(ava, x, y, r)
}

/** Techmino's VKTrack / VKDodge / VKTchW / VKCurW. */
class VkTuning(var track: Boolean = false, var dodge: Boolean = false, var touchWeight: Float = .3f, var currentWeight: Float = .4f)

/** Everything the user can change about the controls. Defaults are Techmino's own (gameTables.lua). */
class ControlsConfig(
    /** Index 0 = Techmino key id 1. Always [KEY_COUNT] entries. */
    val org: List<VKey> = defaultLayout(),
    val tuning: VkTuning = VkTuning(),
    /** Button shape 1..5: circle, octagon, hexagon, diamond, square. */
    var skin: Int = 1,
    var icon: Boolean = true,
    var alpha: Float = .3f,
    /** Press sound volume 0..1. Techmino uses .2; we default to 0 because TETR.IO already sounds every action. */
    var sfx: Float = 0f,
    /** Haptic strength 0 (off)..6. */
    var vib: Int = 2,
    /** 0 = exact Techmino placement, 1 = clusters pushed to the screen edges. */
    var spread: Float = 0f,
    /** Menu size multiplier, .8..1.4 */
    var uiScale: Float = 1f,
    /** Optional assignments for Techmino's Function 1 / Function 2 keys; null hides the key, as Techmino does. */
    var func1: GameAction? = null,
    var func2: GameAction? = null,
) {
    /** The action behind a key id (1-based), or null if that key does nothing. */
    fun actionFor(id: Int): GameAction? = when (id) {
        1 -> GameAction.MOVE_LEFT; 2 -> GameAction.MOVE_RIGHT
        3 -> GameAction.ROTATE_CW; 4 -> GameAction.ROTATE_CCW; 5 -> GameAction.ROTATE_180
        6 -> GameAction.HARD_DROP; 7 -> GameAction.SOFT_DROP; 8 -> GameAction.HOLD
        9 -> func1; 10 -> func2
        else -> null
    }
    companion object {
        /** Techmino has 20 keys; 11..20 are multi-step moves (instant left, zangi...) that would be macros in TETR.IO. */
        const val KEY_COUNT = 10
        fun defaultLayout(): List<VKey> = listOf(
            VKey(true, 80f, 520f, 80f), VKey(true, 320f, 520f, 80f), VKey(true, 1200f, 520f, 80f), VKey(true, 1080f, 640f, 80f),
            VKey(true, 1080f, 400f, 80f), VKey(true, 200f, 400f, 80f), VKey(true, 200f, 640f, 80f), VKey(true, 960f, 520f, 80f),
            VKey(true, 80f, 280f, 80f), VKey(true, 1200f, 280f, 80f),
        )
    }
}
