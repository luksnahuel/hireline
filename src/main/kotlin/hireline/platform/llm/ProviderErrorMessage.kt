package hireline.platform.llm

internal class ProviderErrorMessage(private val summary: String, private val body: String) {
    fun format(): String {
        val snippet = snippetOf(body) ?: return summary
        return "$summary: $snippet"
    }

    private fun snippetOf(raw: String): String? {
        val singleLine = raw.trim().replace(LINE_BREAKS, " ")
        if (singleLine.isEmpty()) return null
        if (singleLine.length <= MAX_BODY_LENGTH) return singleLine
        return singleLine.take(MAX_BODY_LENGTH - ELLIPSIS.length).trimEnd() + ELLIPSIS
    }

    companion object {
        private const val MAX_BODY_LENGTH = 500
        private const val ELLIPSIS = "..."
        private val LINE_BREAKS = Regex("""\s*[\r\n]+\s*""")
    }
}
