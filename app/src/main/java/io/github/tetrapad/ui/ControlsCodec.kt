package io.github.tetrapad.ui

import io.github.tetrapad.input.GameAction
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VKey
import io.github.tetrapad.vk.VkTuning
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * The saved form of the controls. Reading never throws: a field that is missing, of the wrong type or out of range takes
 * its default and everything else is kept, so a damaged save, or one from another version, still gives a usable layout.
 */
internal object ControlsCodec {
    const val VERSION = 1

    /** What a Function key can do, in the order the settings page offers it. */
    val FUNCTIONS: List<GameAction?> = listOf(
        null, GameAction.RETRY, GameAction.EXIT, GameAction.CHAT,
        GameAction.TARGET_1, GameAction.TARGET_2, GameAction.TARGET_3, GameAction.TARGET_4,
    )

    /** Key centres may sit outside the 1280x720 box: anywhere on a screen between 1:1 and 32:9. */
    private val X = -640f..1920f
    private val Y = -280f..1000f
    private val R = 10f..200f
    private val UNIT = 0f..1f

    fun encode(config: ControlsConfig): String = layout(config.org)
        .put("skin", config.skin).put("icon", config.icon).put("alpha", config.alpha)
        .put("sfx", config.sfx).put("vib", config.vib)
        .put("spread", config.spread).put("uiScale", config.uiScale)
        .put("track", config.tuning.track).put("dodge", config.tuning.dodge)
        .put("touchWeight", config.tuning.touchWeight).put("currentWeight", config.tuning.currentWeight)
        .put("func1", config.func1?.bind).put("func2", config.func2?.bind)
        .toString()

    fun decode(json: String?): ControlsConfig {
        val default = ControlsConfig()
        val saved = parse(json) ?: return default
        val touch = saved.float("touchWeight", UNIT, default.tuning.touchWeight)
        return ControlsConfig(
            org = ControlsConfig.defaultLayout().also { read(saved.optJSONArray("keys"), it) },
            tuning = VkTuning(
                track = saved.flag("track", default.tuning.track),
                dodge = saved.flag("dodge", default.tuning.dodge),
                touchWeight = touch,
                currentWeight = maxOf(touch, saved.float("currentWeight", UNIT, default.tuning.currentWeight)),
            ),
            skin = saved.int("skin", 1..5, default.skin),
            icon = saved.flag("icon", default.icon),
            alpha = saved.float("alpha", UNIT, default.alpha),
            sfx = saved.float("sfx", UNIT, default.sfx),
            vib = saved.int("vib", 0..6, default.vib),
            spread = saved.float("spread", UNIT, default.spread),
            uiScale = saved.float("uiScale", .8f..1.4f, default.uiScale),
            func1 = saved.function("func1"),
            func2 = saved.function("func2"),
        )
    }

    fun encodeLayout(org: List<VKey>): String = layout(org).toString()

    /** Overwrites [org] with a saved layout. Returns false and leaves it alone if [json] holds none. */
    fun decodeLayout(json: String?, org: List<VKey>): Boolean {
        val keys = parse(json)?.optJSONArray("keys") ?: return false
        read(keys, org)
        return true
    }

    private fun layout(org: List<VKey>) = JSONObject().put("v", VERSION).put("keys", JSONArray().apply {
        for (key in org) put(JSONObject().put("on", key.ava).put("x", key.x).put("y", key.y).put("r", key.r))
    })

    private fun read(keys: JSONArray?, into: List<VKey>) = ControlsConfig.defaultLayout().forEachIndexed { i, default ->
        val saved = keys?.optJSONObject(i) ?: JSONObject()
        into[i].ava = saved.flag("on", default.ava)
        into[i].x = saved.float("x", X, default.x)
        into[i].y = saved.float("y", Y, default.y)
        into[i].r = saved.float("r", R, default.r)
    }

    private fun parse(json: String?): JSONObject? = try {
        json?.let(::JSONObject)
    } catch (_: JSONException) {
        null
    }

    private fun JSONObject.float(name: String, range: ClosedFloatingPointRange<Float>, default: Float): Float =
        (opt(name) as? Number)?.toFloat()?.takeIf { it in range } ?: default

    /** Checked before it is made an Int, or 4294967299 would wrap around to a valid 3. */
    private fun JSONObject.int(name: String, range: IntRange, default: Int): Int =
        (opt(name) as? Number)?.toDouble()?.takeIf { it >= range.first && it <= range.last }?.toInt() ?: default

    private fun JSONObject.flag(name: String, default: Boolean): Boolean = opt(name) as? Boolean ?: default

    private fun JSONObject.function(name: String): GameAction? =
        (opt(name) as? String)?.let(GameAction::fromBind)?.takeIf { it in FUNCTIONS }
}
