package io.github.tetrapad.web

/**
 * Where the page may go. Only the game itself is ever shown in the app; other sites belong in the user's browser.
 * URLs are expected in the canonical form WebView reports them in: lower-case scheme and host, default port dropped, path never empty.
 */
object NavigationPolicy {
    const val ORIGIN = "https://tetr.io"
    const val GAME_URL = "$ORIGIN/"

    /** The game lives at the root path. "?..." and "#ROOM" are still the game; "/about/..." is a different page. */
    fun isGame(url: String): Boolean =
        url.startsWith(GAME_URL) && (url.length == GAME_URL.length || url[GAME_URL.length] in "?#")

    fun isWeb(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    /** Whether a link that leads away from the game is passed on to the user's browser. Scripts can't leave the app on their own. */
    fun opensInBrowser(url: String, byUser: Boolean): Boolean = byUser && isWeb(url)

    /** Embedded frames (ads, captchas) may show any web content, but not start apps through intent: and the like. */
    fun allowedInFrame(url: String): Boolean =
        isWeb(url) || FRAME_SCHEMES.any { url.startsWith(it, ignoreCase = true) }

    private val FRAME_SCHEMES = listOf("about:", "blob:", "data:")
}
