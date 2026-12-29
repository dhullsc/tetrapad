package io.github.tetrapad.ui

import io.github.tetrapad.input.GameAction
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VkTuning
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlsCodecTest {
    private fun custom() = ControlsConfig(
        tuning = VkTuning(track = true, dodge = true, touchWeight = .25f, currentWeight = .85f),
        skin = 4, icon = false, alpha = .65f, sfx = .4f, vib = 5, spread = .7f, uiScale = 1.25f,
        func1 = GameAction.RETRY, func2 = GameAction.TARGET_3,
    ).apply {
        org[2].apply { ava = false; x = 1111f; y = 222f; r = 130f }
        org[9].apply { x = -155f; y = 0f; r = 10f }
    }

    /** Every value in a fixed order, so whole configs can be compared at once. */
    private fun ControlsConfig.values(): Map<String, Any?> = buildMap {
        org.forEachIndexed { i, k -> put("key${i + 1}", listOf(k.ava, k.x, k.y, k.r)) }
        put("skin", skin); put("icon", icon); put("alpha", alpha); put("sfx", sfx); put("vib", vib)
        put("spread", spread); put("uiScale", uiScale); put("func1", func1); put("func2", func2)
        put("track", tuning.track); put("dodge", tuning.dodge)
        put("touchWeight", tuning.touchWeight); put("currentWeight", tuning.currentWeight)
    }

    private val default = ControlsConfig().values()

    @Test fun everythingSurvivesARoundTrip() {
        val saved = custom()
        assertEquals(saved.values(), ControlsCodec.decode(ControlsCodec.encode(saved)).values())
        assertEquals(default, ControlsCodec.decode(ControlsCodec.encode(ControlsConfig())).values())
    }

    @Test fun theVersionIsStored() =
        assertEquals(ControlsCodec.VERSION, JSONObject(ControlsCodec.encode(ControlsConfig())).getInt("v"))

    @Test fun unreadableSavesGiveDefaults() {
        for (json in listOf(null, "", "null", "{", "[]", "[1,2]", "true", "{\"alpha\":}", "\u0000\u0001", "{}")) {
            assertEquals("for $json", default, ControlsCodec.decode(json).values())
        }
    }

    @Test fun aBadFieldFallsBackAlone() {
        val good = custom().values()
        val bad = mapOf(
            "skin" to listOf(0, 6, -1, 4294967298, "2", true, JSONObject.NULL),
            "icon" to listOf(1, "true", JSONObject.NULL),
            "alpha" to listOf(-.01, 1.01, 1e30, "0.5", JSONArray(), JSONObject.NULL),
            "sfx" to listOf(-1, 2, "loud"),
            "vib" to listOf(-1, 7, 1e20, 4294967299, "3"),
            "spread" to listOf(-.5, 1.5, JSONObject()),
            "uiScale" to listOf(0, .79, 1.41, "big"),
            "track" to listOf(0, "yes"),
            "dodge" to listOf(1, JSONObject.NULL),
            "currentWeight" to listOf(-1, 1.5, "x"),
            "func1" to listOf("hardDrop", "nonsense", 3, true),
            "func2" to listOf("moveLeft", "", JSONObject.NULL),
        )
        for ((field, values) in bad) for (value in values + null) {
            val json = JSONObject(ControlsCodec.encode(custom())).put(field, value).toString()
            assertEquals("$field = $value", good + (field to default[field]), ControlsCodec.decode(json).values())
        }
    }

    @Test fun aBadKeyValueFallsBackAlone() {
        val good = custom().values()
        val fields = listOf("on", "x", "y", "r")
        val bad = mapOf("on" to listOf(1, "true"), "x" to listOf(-641, 1e9, "left"), "y" to listOf(-281, 1001, false), "r" to listOf(0, 9.9, 201, "80"))
        for ((field, values) in bad) for (value in values + null) {
            val root = JSONObject(ControlsCodec.encode(custom()))
            root.getJSONArray("keys").getJSONObject(2).put(field, value)
            val expected = (good["key3"] as List<*>).toMutableList().also { it[fields.indexOf(field)] = (default["key3"] as List<*>)[fields.indexOf(field)] }
            assertEquals("$field = $value", good + ("key3" to expected), ControlsCodec.decode(root.toString()).values())
        }
    }

    @Test fun theKeyListMayBeDamagedOrOfAnotherLength() {
        val root = JSONObject(ControlsCodec.encode(custom()))
        val keys = root.getJSONArray("keys")
        val short = JSONObject(root.toString()).put("keys", JSONArray().put(keys[0]).put("junk").put(keys[2])).toString()
        assertEquals(custom().values() + ("key10" to default["key10"]), ControlsCodec.decode(short).values())
        // Techmino itself stores 20 keys.
        repeat(10) { keys.put(JSONObject().put("on", true).put("x", 1).put("y", 1).put("r", 30)) }
        assertEquals(custom().values(), ControlsCodec.decode(root.toString()).values())
        assertEquals(default["key1"], ControlsCodec.decode(root.put("keys", 5).toString()).values()["key1"])
    }

    @Test fun weightsAreAlwaysConsistent() {
        val json = JSONObject().put("touchWeight", .9).put("currentWeight", .2).toString()
        val tuning = ControlsCodec.decode(json).tuning
        assertEquals(.9f, tuning.touchWeight)
        assertEquals(.9f, tuning.currentWeight)
    }

    @Test fun aNewerVersionIsReadAsFarAsPossible() {
        val json = JSONObject(ControlsCodec.encode(custom())).put("v", 99).put("somethingNew", JSONArray()).toString()
        assertEquals(custom().values(), ControlsCodec.decode(json).values())
    }

    @Test fun aFunctionKeyCanOnlyBeASpareAction() {
        val core = setOf(
            GameAction.MOVE_LEFT, GameAction.MOVE_RIGHT, GameAction.ROTATE_CW, GameAction.ROTATE_CCW,
            GameAction.ROTATE_180, GameAction.HARD_DROP, GameAction.SOFT_DROP, GameAction.HOLD,
        )
        assertEquals(GameAction.entries.toSet() - core, ControlsCodec.FUNCTIONS.filterNotNull().toSet())
        for (action in ControlsCodec.FUNCTIONS) {
            assertEquals(action, ControlsCodec.decode(ControlsCodec.encode(ControlsConfig(func2 = action))).func2)
        }
    }

    @Test fun aSlotHoldsTheLayoutOnly() {
        val slot = ControlsCodec.encodeLayout(custom().org)
        assertEquals(setOf("v", "keys"), JSONObject(slot).keys().asSequence().toSet())
        val target = ControlsConfig(alpha = .9f, skin = 2)
        assertTrue(ControlsCodec.decodeLayout(slot, target.org))
        val keys = custom().values().filterKeys { it.startsWith("key") }
        assertEquals(ControlsConfig(alpha = .9f, skin = 2).values() + keys, target.values())
    }

    @Test fun anEmptySlotLeavesTheLayoutAlone() {
        for (json in listOf(null, "", "{", "{}", "{\"keys\":7}")) {
            val target = custom()
            assertFalse(ControlsCodec.decodeLayout(json, target.org))
            assertEquals(custom().values(), target.values())
        }
    }
}
