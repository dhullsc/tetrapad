package io.github.tetrapad.vk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.luaj.vm2.LuaValue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

/** Plays random multi-finger input into Techmino's own Lua and into [VkModel], comparing everything after every event. */
class VkParityTest {
    @Test fun `presets equal VK changeSet`() {
        val lua = TechminoLua()
        for (n in 1..VkPresets.COUNT) {
            val layout = List(ControlsConfig.KEY_COUNT) { VKey(false, -1f, -1f, -1f) }
            VkPresets.apply(n, layout)
            lua.changeSet(n)
            layout.forEachIndexed { i, key ->
                val org = lua.org(i + 1)
                val expected = listOf(org["ava"].toboolean(), org["x"].tofloat(), org["y"].tofloat(), org["r"].tofloat())
                assertEquals("set $n key ${i + 1}", expected, listOf(key.ava, key.x, key.y, key.r))
            }
        }
    }

    /** Keys that stay put keep whole coordinates, where Float is as exact as Lua's double. So circle edges and ties can be tested too. */
    @Test fun `fixed keys`() = play(exact = true) { it.track = false; it.dodge = nextBoolean() }

    @Test fun `keys that follow the finger`() = play(exact = false) { it.track = true; it.dodge = false }

    @Test fun `keys that follow the finger and push each other`() = play(exact = false) { it.track = true; it.dodge = true }

    private fun play(exact: Boolean, tune: Random.(VkTuning) -> Unit) {
        var events = 0
        var presses = 0
        for (seed in 1..20) {
            val player = Player(Random(seed), exact)
            try {
                repeat(4) { player.game(500, tune) }
            } catch (e: AssertionError) {
                throw AssertionError("seed $seed, event ${player.events}: ${e.message}", e)
            }
            events += player.events
            presses += player.presses
        }
        assertTrue("only $presses presses in $events events", presses > events / 20)
    }
}

private class Finger(var x: Float, var y: Float)

private class Player(private val random: Random, private val exact: Boolean) {
    private val lua = TechminoLua()
    private val layout = ControlsConfig.defaultLayout()
    private val tuning = VkTuning()
    private val log = mutableListOf<String>()
    private val model: VkModel = VkModel(layout, tuning, object : VkModel.Sink {
        override fun pressKey(id: Int) { log += "+$id ${isDown(id)}" }
        override fun releaseKey(id: Int) { log += "-$id ${isDown(id)}" }
    })
    private val fingers = mutableListOf<Finger>()
    var events = 0
    var presses = 0

    private fun isDown(id: Int) = model.keys[id - 1].isDown

    fun game(length: Int, tune: Random.(VkTuning) -> Unit) {
        arrangeKeys()
        random.tune(tuning)
        // Techmino's default weights, or any that its settings page allows (touch weight <= current weight)
        val weights = if (random.nextBoolean()) listOf(.3f, .4f) else listOf(random.nextFloat(), random.nextFloat()).sorted()
        tuning.touchWeight = weights[0]
        tuning.currentWeight = weights[1]
        val hidden = (1..layout.size).filter { random.nextInt(8) == 0 }
        lua.start(layout, tuning) { it !in hidden }
        model.restore({ it !in hidden })
        compare()

        repeat(length) {
            when (random.nextInt(10)) {
                in 0..2 -> if (fingers.size < 6) land()
                in 3..4 -> if (fingers.isNotEmpty()) lift(fingers.random(random))
                else -> move()
            }
        }

        while (fingers.isNotEmpty()) lift(fingers.last())
        move()
        assertTrue("a key is stuck", model.keys.none { it.isDown })
    }

    /** One of the presets, or keys of any size thrown on top of each other, some switched off. */
    private fun arrangeKeys() {
        if (random.nextBoolean()) return VkPresets.apply(random.nextInt(VkPresets.COUNT) + 1, layout)
        for (key in layout) {
            key.ava = random.nextInt(5) > 0
            key.x = random.nextInt(129) * 10f
            key.y = random.nextInt(73) * 10f
            key.r = random.nextInt(3, 16) * 10f
        }
    }

    private fun land() {
        val finger = spot()
        fingers += finger
        lua.touchDown(finger.x, finger.y)
        model.touchDown(finger.x, finger.y)
        compare()
    }

    /** Often lifts some way from where the last move event was, as real fingers do. */
    private fun lift(finger: Finger) {
        fingers -= finger
        if (random.nextBoolean()) drift(finger, 25)
        settle(finger)
        lua.touchUp(finger.x, finger.y)
        model.touchUp(finger.x, finger.y)
        compare()
    }

    /** The next frame, followed by its move event: Techmino handles one per frame. */
    private fun move() {
        val dt = random.nextInt(1, 4) / 64f
        lua.update(dt)
        model.update(dt)
        for (i in fingers.indices) {
            when (random.nextInt(10)) {
                in 0..3 -> drift(fingers[i], 25)
                4 -> fingers[i] = spot()
            }
            settle(fingers[i])
        }
        val points = fingers.flatMap { listOf(it.x, it.y) }.toFloatArray()
        lua.touchMove(points, fingers.size)
        model.touchMove(points, fingers.size)
        compare()
    }

    private fun compare() {
        events++
        presses += log.count { it.startsWith("+") }
        assertEquals("presses and releases", lua.takeEvents(), log.toList())
        log.clear()
        val tolerance = if (exact) 0.0 else 0.01
        model.keys.forEachIndexed { i, ours ->
            val id = i + 1
            val theirs = lua.key(id)
            same("ava", id, theirs, if (ours.ava) 1f else 0f)
            same("isDown", id, theirs, if (ours.isDown) 1f else 0f)
            same("pressTime", id, theirs, ours.pressTime)
            same("x", id, theirs, ours.x, tolerance)
            same("y", id, theirs, ours.y, tolerance)
            same("r", id, theirs, ours.r)
        }
    }

    private fun same(field: String, id: Int, key: LuaValue, ours: Float, tolerance: Double = 0.0) {
        val value = key[field]
        val theirs = if (value.isboolean()) (if (value.toboolean()) 1.0 else 0.0) else value.todouble()
        if (!(abs(theirs - ours) <= tolerance)) fail("$field of key $id is $ours, in Techmino $theirs")
    }

    /** Mostly on or near a key. In exact mode sometimes right on the edge of one, or halfway between two. */
    private fun spot(): Finger {
        val key = model.keys.random(random)
        val finger = Finger(key.x, key.y)
        when (random.nextInt(10)) {
            0 -> drift(finger, 600)
            in 1..2 -> if (exact) toEdge(finger, key.r)
            3 -> if (exact) model.keys.random(random).let { finger.x = (key.x + it.x) / 2; finger.y = (key.y + it.y) / 2 }
            else -> drift(finger, (key.r * 1.1f).toInt())
        }
        settle(finger)
        return finger
    }

    /** Radii are multiples of 10, so a 3-4-5 triangle gives edge points with whole coordinates. */
    private fun toEdge(finger: Finger, r: Float) {
        val (a, b) = listOf(1f to 0f, 0f to 1f, .6f to .8f, .8f to .6f).random(random)
        finger.x += (a * r).roundToInt() * if (random.nextBoolean()) 1 else -1
        finger.y += (b * r).roundToInt() * if (random.nextBoolean()) 1 else -1
    }

    private fun drift(finger: Finger, reach: Int) {
        fun offset() = if (exact) random.nextInt(-reach, reach + 1).toFloat() else (random.nextFloat() * 2 - 1) * reach
        finger.x += offset()
        finger.y += offset()
    }

    /** Positions of moving keys differ from Lua's in the last digits, so keep fingers off edges and ties, where that would matter. */
    private fun settle(finger: Finger) {
        while (!exact && isBorderline(finger)) drift(finger, 1)
    }

    private fun isBorderline(finger: Finger): Boolean {
        val distances = model.keys.filter { it.ava }.map { hypot(finger.x - it.x, finger.y - it.y) to it.r }
        if (distances.any { (d, r) -> abs(d - r) < .05f }) return true
        val hits = distances.filter { (d, r) -> d < r }.map { it.first }.sorted()
        return hits.size > 1 && hits[1] - hits[0] < .05f
    }
}
