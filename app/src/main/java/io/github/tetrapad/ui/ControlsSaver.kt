package io.github.tetrapad.ui

/**
 * Keeps a dragged slider from writing to disk on every step: [save] runs at most once per [interval] ms while changes
 * stream in, and always once more after the last of them.
 */
internal class ControlsSaver(
    private val interval: Long,
    private val clock: () -> Long,
    private val timer: Timer,
    private val save: () -> Unit,
) {
    interface Timer {
        fun start(delay: Long, task: Runnable)
        fun cancel(task: Runnable)
    }

    private val task = Runnable(::write)
    private var waiting = false
    private var last = -interval

    /** A value changed. [settled] = the user is done with it for now, so it is saved at once. */
    fun changed(settled: Boolean) {
        val wait = last + interval - clock()
        when {
            settled || wait <= 0 -> write()
            !waiting -> {
                waiting = true
                timer.start(wait, task)
            }
        }
    }

    /** Saves whatever is still waiting, for when the page goes away. */
    fun flush() {
        if (waiting) write()
    }

    private fun write() {
        if (waiting) timer.cancel(task)
        waiting = false
        last = clock()
        save()
    }
}
