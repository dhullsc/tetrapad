// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.vk

/** The five layouts of virtualKey.lua. Its fifth also places ids 11..20, which are left out: they would be macros in TETR.IO. */
object VkPresets {
    const val COUNT = 5

    /** Where ids 1..10 go, in order. As in Techmino, a negative x or y counts from the right or bottom edge. */
    private class Preset(val r: Float, vararg val at: Pair<Int, Int>)

    private val presets = listOf(
        // Farter's tetr.js set
        Preset(
            80f,
            80 to -200, 320 to -200, -80 to -200, -200 to -80, -200 to -320,
            200 to -320, 200 to -80, -320 to -200, 80 to 280, -80 to 280,
        ),
        // Mirrored tetr.js set
        Preset(
            80f,
            -320 to -200, -80 to -200, 200 to -80, 80 to -200, 200 to -320,
            -200 to -320, -200 to -80, 320 to -200, -80 to 280, 80 to 280,
        ),
        // Author's set, not recommend
        Preset(
            80f,
            80 to -80, 240 to -80, -240 to -80, -400 to -80, -240 to -240,
            -80 to -80, -80 to -240, -80 to -400, 80 to -240, 240 to -240,
        ),
        // Keyboard set
        Preset(
            80f,
            -400 to -80, -80 to -80, 240 to -80, 80 to -80, 240 to -240,
            -240 to -240, -240 to -80, 400 to -80, 80 to -240, 80 to -400,
        ),
        // PC key feedback (top & in a row)
        Preset(
            30f,
            370 to 50, 430 to 50, 250 to 50, 190 to 50, 310 to 50,
            610 to 50, 550 to 50, 490 to 50, 70 to 50, 130 to 50,
        ),
    )

    /** Techmino VK.changeSet: [n] is 1..5. Keys missing from the set become unavailable. */
    fun apply(n: Int, org: List<VKey>) {
        val preset = presets[n - 1]
        org.forEach { it.ava = false }
        preset.at.forEachIndexed { i, (x, y) ->
            val key = org[i]
            key.ava = true
            key.x = if (x < 0) VkSpace.W + x else x.toFloat()
            key.y = if (y < 0) VkSpace.H + y else y.toFloat()
            key.r = preset.r
        }
    }
}
