package io.github.tetrapad

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import io.github.tetrapad.input.GameAction
import io.github.tetrapad.input.KeyBinds
import io.github.tetrapad.input.KeySender
import io.github.tetrapad.ui.ControlsPanels
import io.github.tetrapad.ui.ControlsStore
import io.github.tetrapad.ui.ErrorView
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.KeyFeedback
import io.github.tetrapad.vk.TouchControlsView
import io.github.tetrapad.web.FileTransfers
import io.github.tetrapad.web.GameView
import io.github.tetrapad.web.PageState
import io.github.tetrapad.web.toast

/** The app's one screen. From bottom to top: TETR.IO, the touch controls, their settings, and what shows while TETR.IO isn't there. */
class MainActivity : ComponentActivity(), GameView.Listener {
    private val files = FileTransfers(this)
    private val keys = KeySender({ controls.eventTime }) { down, stroke, downTime, eventTime ->
        game.sendKey(down, stroke, downTime, eventTime)
    }

    private lateinit var config: ControlsConfig
    private lateinit var sample: KeyFeedback
    private lateinit var root: FrameLayout
    private lateinit var game: GameView
    private lateinit var controls: TouchControlsView
    private lateinit var panelsButton: Button
    private lateinit var panels: ControlsPanels
    private lateinit var error: ErrorView

    private var page = PageState()
    private var needsPanelsButton = false
    private var controlsVisible = false
    private var cutout = Insets.NONE
    private var keyboardVisible = false
    private var keyboardHeight = 0
    private var lastBack = -EXIT_WINDOW_MS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        volumeControlStream = AudioManager.STREAM_MUSIC
        createLayers()
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets -> insets.also(::onInsets) }
        onBackPressedDispatcher.addCallback(this) { onBack() }
        lifecycle.addObserver(game)
        hideSystemBars()
        useHighestRefreshRate()
        DebugHooks.install(this, game, ::openPanels)
        game.load()
    }

    private fun createLayers() {
        val store = ControlsStore(this)
        config = store.load()
        sample = KeyFeedback(this)
        game = GameView(this, files, listener = this)
        controls = TouchControlsView(this).apply {
            applyConfig(config)
            setControlsVisible(false)
            onKey = { action, down -> if (down) keys.press(action) else keys.release(action) }
        }
        panelsButton = Button(this, null, android.R.attr.buttonStyleSmall).apply {
            setText(R.string.touch_controls)
            isFocusable = false
            isVisible = false
            setOnClickListener { openPanels() }
        }
        panels = ControlsPanels(this, config, store).apply {
            isVisible = false
            onChanged = {
                controls.applyConfig(config)
                sync()
            }
            onSample = { vib, sfx ->
                sample.configure(vib, sfx)
                sample.press()
            }
            onClosed = {
                sample.close()
                game.requestFocus()
                sync()
            }
        }
        error = ErrorView(this, onRetry = { game.load() })
        root = FrameLayout(this).apply {
            addView(game)
            addView(controls)
            addView(panelsButton, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            addView(panels)
            addView(error)
        }
        setContentView(root)
    }

    /** Brings every layer in line with what the page, the settings and the window are doing. */
    private fun sync() {
        val covered = panels.isOpen || error.isVisible
        val inGame = page.playing || page.spectating
        showControls(page.wantsControls && !covered)
        controls.setTopInset(if (page.banner > 0) cutout.top + page.banner * resources.displayMetrics.density else 0f)
        // Screen readers would otherwise go on reading the page behind.
        game.importantForAccessibility = if (covered) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        panelsButton.isVisible = needsPanelsButton && !inGame && !covered
        root.keepScreenOn = page.playing
        // In menus the page makes room for the keyboard. In a game that would squash the board, so the page only gets told.
        game.setPadding(0, 0, 0, if (inGame) 0 else keyboardHeight)
        game.setEnvironment(cutout, if (inGame) keyboardHeight else 0, config.uiScale)
    }

    private fun showControls(visible: Boolean) {
        if (visible == controlsVisible) return
        controlsVisible = visible
        controls.setControlsVisible(visible)
        if (visible) {
            game.requestFocus()
            // The lobby's chat box, keyboard and all, or an ad may still have the page's focus. The key presses would go there.
            game.leaveTextField()
        } else {
            keys.releaseAll()
        }
        // A thumb coming in from the edge is after a button. If it misses, it must not pull out the navigation bar instead.
        val edges = if (visible) listOf(Rect(0, 0, root.width, root.height)) else emptyList()
        ViewCompat.setSystemGestureExclusionRects(root, edges)
    }

    private fun openPanels() {
        panels.open()
        panels.requestFocus() // so a hardware keyboard operates them and not the page behind; does nothing after a touch
        sync()
    }

    override fun onPageLoading() {
        error.showConnecting()
        sync()
    }

    override fun onPageReset() {
        needsPanelsButton = false
        onPageState(PageState())
    }

    override fun onPageState(state: PageState) {
        page = state
        controls.setMultiplayer(state.multi)
        sync()
    }

    override fun onKeyBinds(style: String, message: String) {
        keys.binds = KeyBinds.parse(message)
        panels.keyScheme = style
    }

    override fun onOpenControls() = openPanels()

    override fun onPageReady(hasEntry: Boolean) {
        needsPanelsButton = !hasEntry
        sync()
    }

    override fun onPageShown() {
        if (!error.isVisible) return
        error.hide()
        game.requestFocus()
        sync()
    }

    override fun onPageFailed(reason: String) {
        error.showError(reason)
        sync()
    }

    private fun onInsets(insets: WindowInsetsCompat) {
        val keyboardWasVisible = keyboardVisible
        keyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
        keyboardHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
        panelsButton.translationY = cutout.top.toFloat()
        if (keyboardWasVisible && !keyboardVisible) {
            hideSystemBars()
            // Closed with Android's own button, the chat box would keep the focus and the controls would not come back.
            if (page.playing) game.leaveTextField()
        }
        sync()
    }

    private fun onBack() {
        when {
            panels.back() -> Unit
            error.isVisible -> finish()
            page.wantsControls -> onBackInGame()
            page.playing && page.chat -> game.leaveTextField()
            else -> game.goBack { pressTwice(R.string.press_again_to_exit, ::finish) }
        }
    }

    /** Leaving is up to the exit button, which TETR.IO wants held, unless the user's own key scheme has no key for it. */
    private fun onBackInGame() {
        if (keys.binds[GameAction.EXIT] != null) toast(R.string.hold_exit) else pressTwice(R.string.press_again_to_leave) { game.load() }
    }

    private fun pressTwice(@StringRes hint: Int, action: () -> Unit) {
        val now = SystemClock.uptimeMillis()
        val again = now - lastBack < EXIT_WINDOW_MS
        lastBack = if (again) -EXIT_WINDOW_MS else now
        if (again) action() else toast(hint)
    }

    override fun onPause() {
        super.onPause()
        releaseKeys()
    }

    override fun onStop() {
        super.onStop()
        sample.close()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars() else releaseKeys()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        useHighestRefreshRate()
        sync()
    }

    private fun releaseKeys() {
        controls.releaseAll()
        keys.releaseAll()
    }

    private fun hideSystemBars() = WindowCompat.getInsetsController(window, root).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }

    /** Not just nice to have: from Android 15 on, games run at 60 Hz unless they ask for more. */
    private fun useHighestRefreshRate() {
        val display = ContextCompat.getDisplayOrDefault(this)
        val current = display.mode
        val fastest = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = fastest.modeId
            preferredRefreshRate = fastest.refreshRate // for displays that change their rate without changing modes
        }
    }

    private companion object {
        const val EXIT_WINDOW_MS = 2_500L
        const val WRAP_CONTENT = FrameLayout.LayoutParams.WRAP_CONTENT
    }
}
