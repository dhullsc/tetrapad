package io.github.tetrapad.input

/**
 * What a touch button can do. Each action is exactly one TETR.IO keybind: one touch = one key press.
 * TETR.IO's rules ban macros, so nothing here may ever expand to more than one key.
 *
 * [bind] is the `data-key` name TETR.IO uses for that binding in its own Config screen.
 */
enum class GameAction(val bind: String) {
    MOVE_LEFT("moveLeft"), MOVE_RIGHT("moveRight"),
    ROTATE_CW("rotateCW"), ROTATE_CCW("rotateCCW"), ROTATE_180("rotate180"),
    HARD_DROP("hardDrop"), SOFT_DROP("softDrop"), HOLD("hold"),
    RETRY("retry"), EXIT("exit"), CHAT("chat"),
    TARGET_1("target1"), TARGET_2("target2"), TARGET_3("target3"), TARGET_4("target4");

    companion object { fun fromBind(name: String): GameAction? = entries.firstOrNull { it.bind == name } }
}
