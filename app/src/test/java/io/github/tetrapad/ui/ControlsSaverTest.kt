package io.github.tetrapad.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ControlsSaverTest {
    private var now = 1000L
    private var due: Pair<Long, Runnable>? = null
    private val saves = mutableListOf<Long>()
    private val timer = object : ControlsSaver.Timer {
        override fun start(delay: Long, task: Runnable) { due = now + delay to task }
        override fun cancel(task: Runnable) { due = null }
    }
    private val saver = ControlsSaver(250, { now }, timer) { saves += now }

    private fun advance(to: Long) {
        due?.takeIf { it.first <= to }?.let { (at, task) -> due = null; now = at; task.run() }
        now = to
    }

    @Test fun aSingleChangeIsSavedAtOnce() {
        saver.changed(settled = false)
        assertEquals(listOf(1000L), saves)
    }

    @Test fun aDraggedSliderSavesAtTheIntervalAndOnceMoreAtTheEnd() {
        for (t in 1000L..1600L step 10) { advance(t); saver.changed(settled = false) }
        assertEquals(listOf(1000L, 1250L, 1500L), saves)
        advance(5000)
        assertEquals(listOf(1000L, 1250L, 1500L, 1750L), saves)
    }

    @Test fun lettingGoSavesImmediatelyAndOnlyOnce() {
        saver.changed(settled = false)
        advance(1010); saver.changed(settled = false)
        advance(1020); saver.changed(settled = true)
        assertEquals(listOf(1000L, 1020L), saves)
        advance(5000)
        assertEquals(listOf(1000L, 1020L), saves)
    }

    @Test fun closingWritesWhatIsStillWaiting() {
        saver.flush()
        assertEquals(emptyList<Long>(), saves)
        saver.changed(settled = false)
        advance(1010); saver.changed(settled = false)
        saver.flush(); saver.flush()
        assertEquals(listOf(1000L, 1010L), saves)
        advance(5000)
        assertEquals(listOf(1000L, 1010L), saves)
    }
}
