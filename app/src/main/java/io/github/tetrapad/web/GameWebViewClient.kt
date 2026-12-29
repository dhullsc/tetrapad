package io.github.tetrapad.web

import android.net.http.SslError
import android.view.KeyEvent
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.tetrapad.R
import java.io.ByteArrayInputStream

/** Keeps the WebView on the game and reports how loading it went. */
internal class GameWebViewClient(private val game: GameView) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        if (!request.isForMainFrame) return !NavigationPolicy.allowedInFrame(url)
        if (game.isHome(url)) return false
        if (request.isRedirect) game.onRedirectedAway(request.url) else game.openLink(url, request.hasGesture())
        return true
    }

    /**
     * Answering with "204 No Content" does what cancelling would. For the page itself, whatever is on screen stays: the backstop
     * for what doesn't ask [shouldOverrideUrlLoading] first, form posts for one.
     */
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val url = request.url.toString()
        val refused = if (request.isForMainFrame) !game.isHome(url) else game.inRound && !GameServers.serve(url)
        return if (refused) WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0))) else null
    }

    override fun onPageCommitVisible(view: WebView, url: String?) = game.onPageVisible(url.orEmpty())

    override fun onPageFinished(view: WebView, url: String?) = game.onPageFinished(url.orEmpty())

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) game.fail(R.string.error_connection, error.description)
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
        // Cloudflare's "checking your browser" page counts as an error too, but the user has to be able to get through it.
        val isChallenge = response.responseHeaders.orEmpty().keys.any { it.equals("cf-mitigated", ignoreCase = true) }
        if (request.isForMainFrame && !isChallenge) game.fail(R.string.error_server, response.statusCode)
    }

    /** A cancelled certificate error is not reported anywhere else. Wi-Fi networks with a sign-in page typically cause one. */
    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        if (game.isHome(error.url)) game.fail(R.string.error_certificate)
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        game.onRendererGone()
        return true
    }

    /** The default gives the key back to Android, where arrows move the focus and Escape turns into Back. */
    override fun onUnhandledKeyEvent(view: WebView, event: KeyEvent) = Unit
}
