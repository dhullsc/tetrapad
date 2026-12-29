package io.github.tetrapad.vk

/**
 * Techmino's virtual screen (Zframework `SCR.xOy`): a 1280x720 box, scaled uniformly and centred.
 * All key positions and radii are stored in these units, so layouts match Techmino's numbers exactly.
 */
class VkSpace {
    var k = 1f; private set
    var ox = 0f; private set
    var oy = 0f; private set

    fun resize(widthPx: Int, heightPx: Int) {
        k = minOf(widthPx / W, heightPx / H).coerceAtLeast(0.01f)
        ox = (widthPx - W * k) / 2f
        oy = (heightPx - H * k) / 2f
    }
    fun toX(px: Float) = (px - ox) / k
    fun toY(px: Float) = (px - oy) / k
    fun pxX(x: Float) = ox + x * k
    fun pxY(y: Float) = oy + y * k

    /** Horizontal shift (units) that [spread] 0..1 applies to a key at [x]: 0 = Techmino's spot, 1 = box edge meets screen edge. */
    fun spreadShift(x: Float, spread: Float): Float {
        val d = ox / k * spread
        return if (x < W / 2) -d else if (x > W / 2) d else 0f
    }
    companion object { const val W = 1280f; const val H = 720f }
}
