// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.ui

import io.github.tetrapad.input.GameAction
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VKey
import io.github.tetrapad.vk.VkPresets
import io.github.tetrapad.vk.VkTuning

/** Names of the core moves, key ids 1..8. */
internal val MOVE_NAMES = listOf(
    "Move left", "Move right", "Rotate right", "Rotate left", "Rotate 180", "Hard drop", "Soft drop", "Hold",
)

internal fun functionName(action: GameAction?): String = when (action) {
    null -> "Off"
    GameAction.RETRY -> "Retry"
    GameAction.EXIT -> "Forfeit"
    GameAction.CHAT -> "Chat"
    else -> "Target ${action.bind.last()}"
}

internal fun ControlsConfig.keyName(id: Int): String = MOVE_NAMES.getOrNull(id - 1) ?: functionName(actionFor(id))

/** Whether key [id] is on screen at all: switched on, and not a Function key without a job. */
internal fun ControlsConfig.shows(id: Int): Boolean = org[id - 1].ava && actionFor(id) != null

internal fun ControlsConfig.missingMoves(): List<String> = MOVE_NAMES.filterIndexed { i, _ -> !org[i].ava }

/** An assigned Function key must also be switched on, whatever a loaded layout said about it. */
internal fun ControlsConfig.assign(id: Int, action: GameAction?) {
    if (id == 9) func1 = action else func2 = action
    if (action != null) org[id - 1].ava = true
}

/** Back to defaults without replacing the objects other parts of the app hold on to. */
internal fun ControlsConfig.reset() {
    val default = ControlsConfig()
    org.zip(default.org) { key, d -> key.ava = d.ava; key.x = d.x; key.y = d.y; key.r = d.r }
    tuning.track = default.tuning.track
    tuning.dodge = default.tuning.dodge
    tuning.touchWeight = default.tuning.touchWeight
    tuning.currentWeight = default.tuning.currentWeight
    skin = default.skin
    icon = default.icon
    alpha = default.alpha
    sfx = default.sfx
    vib = default.vib
    spread = default.spread
    uiScale = default.uiScale
    func1 = default.func1
    func2 = default.func2
}

/** The preset (1..5) this layout still has the positions of, or 0 once keys were moved or resized. */
internal fun presetOf(org: List<VKey>): Int {
    val trial = org.map(VKey::copy)
    return (1..VkPresets.COUNT).firstOrNull { n ->
        VkPresets.apply(n, trial)
        trial.indices.all { trial[it].x == org[it].x && trial[it].y == org[it].y && trial[it].r == org[it].r }
    } ?: 0
}

// A touched key moves to finger * touchWeight + where it is now * (1 - currentWeight) + its own spot * the rest, so
// touchWeight <= currentWeight must hold. Like the sliders in setting_touchSwitch.lua, moving one pushes the other along.
internal fun VkTuning.slideTouch(weight: Float) {
    touchWeight = weight
    currentWeight = maxOf(currentWeight, weight)
}

internal fun VkTuning.slideCurrent(weight: Float) {
    currentWeight = weight
    touchWeight = minOf(touchWeight, weight)
}
