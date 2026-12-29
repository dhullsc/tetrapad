package io.github.tetrapad.web

import org.json.JSONException
import org.json.JSONObject
import java.util.Base64

/**
 * A message from assets/page.js. Every script on the page, ads included, can post to the same bridge,
 * so [parse] accepts only what the protocol defines and drops the rest.
 */
sealed interface PageMessage {
    /** A new page has replaced the previous one. Sent by [PageScript.install]. */
    data object Started : PageMessage

    data class State(val state: PageState) : PageMessage

    /** [json] is the whole message, as KeyBinds.parse expects it. */
    data class Binds(val style: String, val json: String) : PageMessage

    /** The user tapped our entry in the site's Config menu. */
    data object OpenControls : PageMessage

    /** The page is up. [hasEntry] is false if our entry could not be added to its Config menu. */
    data class Ready(val hasEntry: Boolean) : PageMessage

    /** The contents of a blob: download, empty if the page could not read it. [name] is untrusted, see [FileNames]. */
    class File(val name: String, val mime: String, val bytes: ByteArray) : PageMessage

    companion object {
        const val MAX_FILE_BYTES = 16 * 1024 * 1024
        private const val MAX_FILE_CHARS = (MAX_FILE_BYTES + 2) / 3 * 4
        private const val MAX_CHARS = MAX_FILE_CHARS + 4096
        private const val MAX_BINDS_CHARS = 16 * 1024
        private const val MAX_BANNER = 200
        private val KEY_STYLES = setOf("guideline", "wasd", "custom")

        fun parse(raw: String): PageMessage? {
            if (raw.length > MAX_CHARS) return null
            return try {
                parse(raw, JSONObject(raw))
            } catch (_: JSONException) {
                null
            } catch (_: StackOverflowError) { // Android's JSON code recurses into nested input without a limit
                null
            }
        }

        private fun parse(raw: String, json: JSONObject): PageMessage? = when (json.optString("t")) {
            "start" -> Started
            "state" -> State(
                PageState(
                    playing = json.optBoolean("playing"),
                    chat = json.optBoolean("chat"),
                    drawer = json.optBoolean("drawer"),
                    spectating = json.optBoolean("spectating"),
                    multi = json.optBoolean("multi"),
                    menu = json.optString("menu", "none"),
                    banner = json.optInt("banner").coerceIn(0, MAX_BANNER),
                ),
            )
            "binds" -> json.optString("style").takeIf { it in KEY_STYLES && raw.length <= MAX_BINDS_CHARS }?.let { Binds(it, raw) }
            "open" -> OpenControls
            "ready" -> Ready(json.optBoolean("entry"))
            "file" -> file(json)
            else -> null
        }

        private fun file(json: JSONObject): File? {
            val base64 = json.optString("b64")
            if (base64.length > MAX_FILE_CHARS) return null
            val bytes = try {
                Base64.getDecoder().decode(base64)
            } catch (_: IllegalArgumentException) {
                return null
            }
            return File(json.optString("name"), json.optString("mime"), bytes)
        }
    }
}
