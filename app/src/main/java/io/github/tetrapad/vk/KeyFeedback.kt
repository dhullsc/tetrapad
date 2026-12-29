// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.vk

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.Message
import android.os.Process
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * How a press feels and sounds: Techmino's VIB and its 'virtualKey' effect (a synthesised tick here).
 *
 * Vibrator and AudioTrack calls wait for other processes, so they run on a thread of their own and [press] only posts to it.
 */
class KeyFeedback(context: Context) {
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private var worker: Worker? = null

    /** [vib] is 0 (off)..6, [sfx] 0 (off)..1. With both off there is no thread and nothing is loaded. */
    fun configure(vib: Int, sfx: Float) {
        if (vib == 0 && sfx == 0f) return close()
        val running = worker ?: Worker(startThread(), vibrator).also { worker = it }
        running.obtainMessage(CONFIGURE, vib, sfx.toRawBits()).sendToTarget()
    }

    fun press() {
        worker?.sendEmptyMessage(PRESS)
    }

    fun close() {
        worker?.sendEmptyMessage(CLOSE)
        worker = null
    }

    private fun startThread() = HandlerThread("KeyFeedback", Process.THREAD_PRIORITY_AUDIO).apply { start() }

    private class Worker(thread: HandlerThread, private val vibrator: Vibrator) : Handler(thread.looper) {
        private var buzz: VibrationEffect? = null
        private var tick: AudioTrack? = null

        override fun handleMessage(msg: Message) {
            when (msg.what) {
                CONFIGURE -> {
                    buzz = if (msg.arg1 == 0) null
                    else VibrationEffect.createOneShot(LEVELS_MS[msg.arg1 - 1], VibrationEffect.DEFAULT_AMPLITUDE)
                    setVolume(Float.fromBits(msg.arg2))
                }
                PRESS -> {
                    buzz?.let { vibrator.vibrate(it) }
                    tick?.run { stop(); reloadStaticData(); play() }
                }
                CLOSE -> {
                    setVolume(0f)
                    looper.quit()
                }
            }
        }

        private fun setVolume(sfx: Float) {
            if (sfx > 0f) {
                if (tick == null) tick = loadTick()
                tick?.setVolume(sfx.pow(1.626f)) // Techmino's volume curve (sfx.lua)
            } else {
                tick?.release()
                tick = null
            }
        }
    }

    private companion object {
        const val CONFIGURE = 0
        const val PRESS = 1
        const val CLOSE = 2

        /** The level table of vibrate.lua from its first non-zero entry on. */
        val LEVELS_MS = longArrayOf(10, 16, 23, 30, 40, 50)

        /** Null if the device has no audio track to spare: the keys work just as well without the sound. */
        fun loadTick(): AudioTrack? {
            // Only a track at the output's own rate gets the low latency mixer.
            val rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
            val samples = synthesize(rate)
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
                    .build()
            } catch (_: UnsupportedOperationException) {
                return null
            }
            if (track.write(samples, 0, samples.size) == samples.size) return track
            track.release()
            return null
        }

        /** 20 ms of a 2 kHz ping that has all but died away after 10. */
        fun synthesize(rate: Int) = ShortArray(rate / 50) { i ->
            val t = i.toDouble() / rate
            (Short.MAX_VALUE * sin(2 * PI * 2000 * t) * exp(-t / .002)).toInt().toShort()
        }
    }
}
