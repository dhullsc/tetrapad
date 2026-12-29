package io.github.tetrapad.vk

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyFeedbackTest {
    private val feedback = KeyFeedback(InstrumentationRegistry.getInstrumentation().targetContext)
    private val others = running()

    /** The work is done on another thread, where an exception would end the whole process. */
    @Test fun survivesFastPressesAtEverySetting() {
        for (level in 0..6) {
            feedback.configure(level, level / 6f)
            repeat(10) {
                feedback.press()
                SystemClock.sleep(3)
            }
        }
        feedback.close()
        feedback.press()
        assertThreads(0)
    }

    @Test fun onlyRunsAThreadWhileSwitchedOn() {
        feedback.configure(0, 0f)
        assertThreads(0)
        feedback.configure(2, 0f)
        feedback.configure(0, .5f)
        assertThreads(1)
        feedback.configure(0, 0f)
        assertThreads(0)
    }

    private fun assertThreads(expected: Int) {
        val deadline = SystemClock.uptimeMillis() + 2000
        while (running() - others != expected && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(10)
        assertEquals(expected, running() - others)
    }

    private fun running() = Thread.getAllStackTraces().keys.count { it.name == "KeyFeedback" }
}
