package io.github.tetrapad.web

/**
 * The servers TETR.IO itself uses. During a round the page can load things from these and no others, so no ad is requested,
 * loaded or counted, and the hundreds of requests that go into choosing one don't compete with the game. In the menus
 * everything works as usual. The live connection to the game is a WebSocket, which this doesn't apply to.
 */
internal object GameServers {
    private val DOMAINS = setOf(
        "tetr.io", "osk.sh",
        "kagari.moe", "sentry-cdn.com", "cloudflareinsights.com", // the game's own statistics and error reports
        "challenges.cloudflare.com", "hcaptcha.com", // "are you human?", which may come up at any time
    )

    /** Whether [url] is on one of them, or not on the web at all: "blob:", "data:" and the like. */
    fun serve(url: String): Boolean {
        if (!NavigationPolicy.isWeb(url)) return true
        var domain = HOST.find(url)?.groupValues?.get(1)?.lowercase() ?: return false
        while (domain !in DOMAINS) domain = domain.substringAfter('.', missingDelimiterValue = "").ifEmpty { return false }
        return true
    }

    private val HOST = Regex("^https?://([^/?#:@]+)(?::\\d+)?(?:[/?#]|$)", RegexOption.IGNORE_CASE)
}
