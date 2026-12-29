package io.github.tetrapad.vk

import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.TRUE
import org.luaj.vm2.LuaValue.valueOf
import org.luaj.vm2.lib.jse.JsePlatform

/** Techmino's own virtualKey.lua and scenes/game.lua, unmodified, running on LuaJ with stubs.lua underneath. */
class TechminoLua {
    private val globals = JsePlatform.standardGlobals()
    private val vk: LuaValue
    private val scene: LuaValue

    init {
        run("stubs.lua")
        vk = run("virtualKey.lua")
        globals["VK"] = vk
        scene = run("game.lua")
    }

    private fun run(file: String): LuaValue =
        checkNotNull(javaClass.getResourceAsStream("/techmino/$file")).reader().use { globals.load(it, file).call() }

    /** Sets SETTING and VK_ORG, then enters the game scene as for a new game, which restores the live keys. */
    fun start(layout: List<VKey>, tuning: VkTuning, available: (Int) -> Boolean) {
        val setting = globals["SETTING"]
        setting["VKTrack"] = valueOf(tuning.track)
        setting["VKDodge"] = valueOf(tuning.dodge)
        setting["VKTchW"] = valueOf(tuning.touchWeight.toDouble())
        setting["VKCurW"] = valueOf(tuning.currentWeight.toDouble())
        layout.forEachIndexed { i, key ->
            val org = org(i + 1)
            org["ava"] = valueOf(key.ava)
            org["x"] = valueOf(key.x.toDouble())
            org["y"] = valueOf(key.y.toDouble())
            org["r"] = valueOf(key.r.toDouble())
            globals["PLAYERS"][1]["keyAvailable"][i + 1] = valueOf(available(i + 1))
        }
        globals["GAME"]["init"] = TRUE
        scene["enter"].call()
    }

    fun changeSet(n: Int) { vk["changeSet"].call(valueOf(n)) }

    /** `VK_ORG[id]`: a table with ava, x, y, r. */
    fun org(id: Int): LuaValue = globals["VK_ORG"][id]

    /** `VK.keys[id]`: the same plus isDown and pressTime. */
    fun key(id: Int): LuaValue = vk["keys"][id]

    /** One game frame. The scene looks at only one touchMove per frame. */
    fun update(dt: Float) { scene["update"].call(valueOf(dt.toDouble())) }

    fun touchDown(x: Float, y: Float) { scene["touchDown"].call(valueOf(x.toDouble()), valueOf(y.toDouble())) }

    fun touchUp(x: Float, y: Float) { scene["touchUp"].call(valueOf(x.toDouble()), valueOf(y.toDouble())) }

    fun touchMove(points: FloatArray, count: Int) {
        val touches = LuaTable()
        for (i in 0 until 2 * count) touches[i + 1] = valueOf(points[i].toDouble())
        globals["TOUCHES"] = touches
        scene["touchMove"].call()
    }

    /** What has reached the player since the last call: "+3 false" is a press of key 3 while its button still showed as up. */
    fun takeEvents(): List<String> {
        val events = globals["EVENTS"]
        globals["EVENTS"] = LuaTable()
        return (1..events.length()).map { events[it].tojstring() }
    }
}

private operator fun LuaValue.set(key: String, value: LuaValue) = set(key, value)
private operator fun LuaValue.set(key: Int, value: LuaValue) = set(key, value)
