package io.github.tetrapad.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.core.graphics.Insets
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import io.github.tetrapad.BuildConfig
import io.github.tetrapad.R
import io.github.tetrapad.input.KeyStroke

/**
 * TETR.IO, full screen. Loads the game, never lets it be navigated away, and talks to assets/page.js.
 * The WebView inside is replaced if its renderer process dies.
 */
@SuppressLint("ViewConstructor")
class GameView(context: Context, private val files: FileTransfers, private val listener: Listener) :
    FrameLayout(context), DefaultLifecycleObserver {

    interface Listener {
        /** The game is being fetched and there is nothing to see yet. [onPageShown] or [onPageFailed] follows. */
        fun onPageLoading()

        /** Whatever the previous page reported no longer holds. */
        fun onPageReset()
        fun onPageState(state: PageState)

        /** The key scheme set in TETR.IO; [message] is what KeyBinds.parse takes. */
        fun onKeyBinds(style: String, message: String)
        fun onOpenControls()

        /** [hasEntry]: the site's Config menu has our entry, so the app needs no button of its own. */
        fun onPageReady(hasEntry: Boolean)

        /** The first contents are on screen. */
        fun onPageShown()
        fun onPageFailed(reason: String)
    }

    private val script = PageScript.install(js = asset("page.js"), css = asset("page.css"))
    private val chromeClient = GameChromeClient(this, files)

    /** The page the app itself asked for. Also read by WebView's network thread. */
    @Volatile private var home = NavigationPolicy.GAME_URL

    /** The user is playing, so only [GameServers] are let through. Also read by WebView's network thread. */
    @Volatile internal var inRound = false
        private set
    private var web = createWebView()
    private var state = PageState()
    private var env = ""
    private var visible = false
    private var failed = false
    private var ready = false
    private var awaitingFile = false
    private val giveUpOnFile = Runnable {
        awaitingFile = false
        context.toast(R.string.file_not_saved)
    }
    private var started = false
    private var loadOnStart = false
    private var lastCrash = -CRASH_LOOP_MS

    fun load(url: String = NavigationPolicy.GAME_URL) {
        home = url
        visible = false
        failed = false
        loadOnStart = false
        reset()
        listener.onPageLoading()
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) web.loadUrl(url) else fail(R.string.error_old_webview)
    }

    /** Nothing the previous page reported holds any more. */
    private fun reset() {
        state = PageState()
        inRound = false
        ready = false
        web.ignoreLongPress = false
        listener.onPageReset()
    }

    fun sendKey(down: Boolean, stroke: KeyStroke, downTime: Long, eventTime: Long) = web.sendKey(down, stroke, downTime, eventTime)

    /** Tells the page what covers it, in screen pixels: camera cutouts and, if the page was not made smaller for it, the keyboard. */
    fun setEnvironment(safe: Insets, keyboard: Int, scale: Float) {
        val density = resources.displayMetrics.density
        val next = PageScript.setEnv(
            left = safe.left / density, top = safe.top / density, right = safe.right / density, bottom = safe.bottom / density,
            keyboard = keyboard / density, scale = scale,
        )
        if (next == env) return
        env = next
        web.evaluateJavascript(env, null)
    }

    /** One step back in the site's own menus. [atHome] is called if there is none, or if the page doesn't answer. */
    fun goBack(atHome: () -> Unit) {
        var answered = false
        fun answer(result: String?) {
            if (answered) return
            answered = true
            when (result?.trim('"')) {
                "back", "dialog" -> Unit
                "escape" -> pressEscape()
                else -> atHome()
            }
        }
        web.evaluateJavascript(PageScript.back(), ::answer)
        postDelayed({ answer(null) }, BACK_TIMEOUT_MS)
    }

    /** Takes the page's focus from the chat box or any other text field, closing the keyboard, and from an ad that was tapped. */
    fun leaveTextField() = web.evaluateJavascript(PageScript.BLUR, null)

    private fun pressEscape() {
        val downTime = SystemClock.uptimeMillis()
        sendKey(true, ESCAPE, downTime, downTime)
        postDelayed({ sendKey(false, ESCAPE, downTime, SystemClock.uptimeMillis()) }, KEY_PRESS_MS)
    }

    override fun onStart(owner: LifecycleOwner) {
        started = true
        web.onResume()
        setMuted(false)
        if (loadOnStart) load()
    }

    /** Hides the page rather than freezing it, so its connection to the server lasts until Android itself freezes the app. */
    override fun onStop(owner: LifecycleOwner) {
        started = false
        web.onPause()
        setMuted(true)
        CookieManager.getInstance().flush()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        chromeClient.destroy()
        removeAllViews()
        web.destroy()
    }

    private fun setMuted(muted: Boolean) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO)) WebViewCompat.setAudioMuted(web, muted)
    }

    private fun createWebView(): GameWebView {
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        val web = GameWebView(context)
        web.webViewClient = GameWebViewClient(this)
        web.webChromeClient = chromeClient
        web.setDownloadListener { url, _, _, _, length -> onDownload(url, length) }
        val game = setOf(NavigationPolicy.ORIGIN)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(web, "TetraPad", game) { _, message, origin, isMainFrame, _ ->
                if (isMainFrame && origin.toString() == NavigationPolicy.ORIGIN && message.type == WebMessageCompat.TYPE_STRING) {
                    message.data?.let(PageMessage::parse)?.let(::onMessage)
                }
            }
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, script, game)
        }
        addView(web)
        web.requestFocus()
        return web
    }

    private fun onMessage(message: PageMessage) {
        when (message) {
            is PageMessage.Started -> {
                reset()
                web.evaluateJavascript(env, null) // in time for the first thing the page draws
            }
            is PageMessage.State -> {
                state = message.state
                inRound = state.playing
                web.ignoreLongPress = state.wantsControls
                listener.onPageState(state)
            }
            is PageMessage.Binds -> listener.onKeyBinds(message.style, message.json)
            is PageMessage.OpenControls -> if (!state.playing) listener.onOpenControls()
            is PageMessage.Ready -> {
                ready = true
                listener.onPageReady(message.hasEntry)
            }
            is PageMessage.File -> if (awaitingFile) {
                awaitingFile = false
                removeCallbacks(giveUpOnFile)
                if (message.bytes.isEmpty()) giveUpOnFile.run() else files.save(message)
            }
        }
    }

    internal fun isHome(url: String): Boolean = url == home || NavigationPolicy.isGame(url)

    internal fun onPageVisible(url: String) {
        injectIfNeeded(url)
        if (failed) return
        visible = true
        listener.onPageShown()
    }

    internal fun onPageFinished(url: String) {
        if (isHome(url)) onPageVisible(url) // should have been said by now, but if not, the game would stay covered
        // page.js reports in long before this. If it didn't, the site has changed too much for it to work.
        if (!ready) listener.onPageReady(hasEntry = false)
    }

    /** For WebViews that can't run page.js at document start. */
    private fun injectIfNeeded(url: String) {
        if (NavigationPolicy.isGame(url) && !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            web.evaluateJavascript(script, null)
        }
    }

    internal fun fail(@StringRes reason: Int, vararg details: Any) {
        failed = true
        loadOnStart = true // the user may be off to the Wi-Fi settings, and coming back is as good as "Try again"
        reset()
        listener.onPageFailed(context.getString(reason, *details))
    }

    /** The site answered with a redirect to somewhere else. If the game is already on screen it simply stays there. */
    internal fun onRedirectedAway(target: Uri) {
        if (!visible) fail(R.string.error_redirect, target.host.orEmpty())
    }

    internal fun openLink(url: String, byUser: Boolean) {
        if (NavigationPolicy.opensInBrowser(url, byUser)) openInBrowser(url)
    }

    private fun openInBrowser(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: RuntimeException) { // no browser, one that is not open to other apps, or an address too long to pass on
            context.toast(R.string.no_browser)
        }
    }

    private fun onDownload(url: String, length: Long) {
        when {
            // WebView doesn't say who asked for a download, and an ad can start one without being touched.
            NavigationPolicy.isWeb(url) -> openLink(url, byUser = SystemClock.uptimeMillis() - web.lastTouch < TAP_TO_DOWNLOAD_MS)
            !url.startsWith("blob:") -> context.toast(R.string.file_not_saved)
            length > PageMessage.MAX_FILE_BYTES -> context.toast(R.string.file_too_big)
            else -> {
                awaitingFile = true
                removeCallbacks(giveUpOnFile)
                postDelayed(giveUpOnFile, FILE_TIMEOUT_MS)
                web.evaluateJavascript(PageScript.saveBlob(url), null)
            }
        }
    }

    internal fun onRendererGone() {
        removeAllViews()
        web.destroy()
        web = createWebView()
        val now = SystemClock.elapsedRealtime()
        val crashLoop = now - lastCrash < CRASH_LOOP_MS
        lastCrash = now
        when {
            crashLoop -> fail(R.string.error_crashed)
            started -> load()
            else -> loadOnStart = true
        }
    }

    private fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }

    private companion object {
        const val BACK_TIMEOUT_MS = 500L
        const val KEY_PRESS_MS = 40L
        const val FILE_TIMEOUT_MS = 10_000L
        const val TAP_TO_DOWNLOAD_MS = 10_000L
        const val CRASH_LOOP_MS = 30_000L
        val ESCAPE = KeyStroke("Escape", KeyEvent.KEYCODE_ESCAPE, 1)
    }
}
