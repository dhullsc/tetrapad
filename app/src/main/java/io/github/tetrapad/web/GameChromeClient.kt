package io.github.tetrapad.web

import android.net.Uri
import android.os.Message
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** New windows, file inputs and "leave this page?" prompts. */
internal class GameChromeClient(private val game: GameView, private val files: FileTransfers) : WebChromeClient() {
    private var linkCatcher: WebView? = null

    /** The new window's address is only known once it starts loading, so an invisible WebView takes the window and catches that. */
    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
        if (!isUserGesture) return false
        close(linkCatcher)
        val catcher = WebView(view.context)
        catcher.settings.blockNetworkLoads = true
        catcher.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                game.openLink(request.url.toString(), byUser = true)
                game.post { close(view) }
                return true
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                close(view)
                return true
            }
        }
        linkCatcher = catcher
        (resultMsg.obj as WebView.WebViewTransport).webView = catcher
        resultMsg.sendToTarget()
        return true
    }

    fun destroy() = close(linkCatcher)

    private fun close(catcher: WebView?) {
        catcher?.destroy()
        if (linkCatcher === catcher) linkCatcher = null
    }

    override fun onShowFileChooser(webView: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean =
        files.pick(params, callback)

    /** Links that lead away open elsewhere and the game stays, so "leave this page?" would be a pointless question. */
    override fun onJsBeforeUnload(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
        result.confirm()
        return true
    }
}
