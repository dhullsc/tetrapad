package io.github.tetrapad

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.tetrapad.input.KeyStroke
import io.github.tetrapad.web.GameView

/**
 * Remote control for tests, in debug builds only:
 *
 *     adb shell am broadcast -a tp.debug --es op key --ei code 21 --ei scan 105 --ei hold 300
 *     adb shell am broadcast -a tp.debug --es op url --es url file:///android_asset/keytest.html
 *     adb shell am broadcast -a tp.debug --es op panels
 */
internal object DebugHooks {
    private const val DEFAULT_HOLD_MS = 40

    fun install(activity: ComponentActivity, game: GameView, openPanels: () -> Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.getStringExtra("op")) {
                    "key" -> {
                        val stroke = KeyStroke("", keyCode = intent.getIntExtra("code", 0), scanCode = intent.getIntExtra("scan", 0))
                        press(game, stroke, intent.getIntExtra("hold", DEFAULT_HOLD_MS).toLong())
                    }
                    "url" -> intent.getStringExtra("url")?.let(game::load)
                    "panels" -> openPanels()
                }
            }
        }
        // The permission is one that adb has and other apps can't get.
        ContextCompat.registerReceiver(
            activity, receiver, IntentFilter("tp.debug"), Manifest.permission.DUMP, null, ContextCompat.RECEIVER_EXPORTED,
        )
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = activity.unregisterReceiver(receiver)
        })
    }

    private fun press(game: GameView, stroke: KeyStroke, holdMillis: Long) {
        val downTime = SystemClock.uptimeMillis()
        game.sendKey(true, stroke, downTime, downTime)
        game.postDelayed({ game.sendKey(false, stroke, downTime, SystemClock.uptimeMillis()) }, holdMillis)
    }
}
