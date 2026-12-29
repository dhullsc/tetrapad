package io.github.tetrapad

import androidx.activity.ComponentActivity
import io.github.tetrapad.web.GameView

/** The real one is in the debug source set. */
@Suppress("UNUSED_PARAMETER")
internal object DebugHooks {
    fun install(activity: ComponentActivity, game: GameView, openPanels: () -> Unit) = Unit
}
