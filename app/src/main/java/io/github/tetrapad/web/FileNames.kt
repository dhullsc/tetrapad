package io.github.tetrapad.web

/** Names and types of files that pass between the page and Android's file dialogs. */
object FileNames {
    private const val MAX_LENGTH = 80
    private const val MAX_EXTENSION = 10

    /** Control and invisible characters (some reverse the displayed text, hiding the real extension) and those file systems reserve. */
    private val UNSAFE = Regex("""[\p{Cc}\p{Cf}<>:"|?*]""")
    private val ANYTHING = arrayOf("*/*")

    /** Makes a [name] the page came up with safe to suggest in a save dialog, or gives [fallback] if nothing is left of it. */
    fun sanitize(name: String, fallback: String): String {
        val clean = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(UNSAFE, "")
            .trim { it.isWhitespace() || it == '.' }
        if (clean.isEmpty()) return fallback
        if (clean.length <= MAX_LENGTH) return clean
        val extension = clean.substringAfterLast('.', "").takeIf { it.length in 1..MAX_EXTENSION }?.let { ".$it" }.orEmpty()
        return clean.take(MAX_LENGTH - extension.length).trimEnd { it.isHighSurrogate() || it.isWhitespace() || it == '.' } + extension
    }

    /**
     * MIME types for Android's file picker from an `<input accept>` list. The picker can't filter by file extension,
     * so one that Android has no type for (.ttr, .ttc) means offering every file.
     */
    fun pickerTypes(accept: List<String>, mimeOf: (extension: String) -> String?): Array<String> {
        val types = accept.flatMap { it.split(',') }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.map {
            when {
                it.startsWith('.') -> mimeOf(it.drop(1)) ?: return ANYTHING
                '/' in it -> it
                else -> return ANYTHING
            }
        }
        return if (types.isEmpty()) ANYTHING else types.distinct().toTypedArray()
    }
}
