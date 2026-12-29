package io.github.tetrapad.web

import org.json.JSONObject

/** The JavaScript this app runs in the page. */
internal object PageScript {
    /**
     * page.js with page.css inlined. The guard keeps it out of iframes and makes running it twice harmless.
     * "start" says that a new page has taken the place of the old one, ahead of anything the new one reports.
     */
    fun install(js: String, css: String): String =
        "if(window===window.top&&!window.__tetrapad)(()=>{" +
            "window.TetraPad&&TetraPad.postMessage('{\"t\":\"start\"}');const CSS=${JSONObject.quote(css)};\n$js\n})()"

    fun setEnv(left: Float, top: Float, right: Float, bottom: Float, keyboard: Float, scale: Float): String {
        val env = JSONObject()
        for ((key, value) in listOf("l" to left, "t" to top, "r" to right, "b" to bottom, "ime" to keyboard, "scale" to scale)) {
            env.put(key, value.toDouble())
        }
        return call("setEnv", env.toString())
    }

    fun back(): String = call("back", "")
    fun saveBlob(url: String): String = call("saveBlob", JSONObject.quote(url))

    /** Takes focus away from the text field that has it, which also closes the keyboard, or from a frame, which would get the key presses. */
    const val BLUR = "document.activeElement&&document.activeElement.blur()"

    private fun call(function: String, argument: String) = "window.__tetrapad&&__tetrapad.$function($argument)"
}
