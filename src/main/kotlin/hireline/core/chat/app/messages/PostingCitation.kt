package hireline.core.chat.app.messages

internal class PostingCitation(private val posting: FoundPosting) {
    fun toMarkdown(): String {
        val text = "${asLiteralText(posting.title)} — ${asLiteralText(posting.company)}"
        if (!WEB_URL.containsMatchIn(posting.url)) return text
        return "[$text](${asLinkTarget(posting.url)})"
    }

    private fun asLiteralText(thirdPartyText: String): String =
        thirdPartyText.replace(LINE_BREAK, " ").replace(MARKDOWN_PUNCTUATION, """\\$0""")

    private fun asLinkTarget(url: String): String =
        url.replace(BREAKS_LINK_TARGET) { percentEncoded(it.value) }

    private fun percentEncoded(text: String): String =
        text.toByteArray().joinToString("") { "%%%02X".format(it) }

    companion object {
        private val WEB_URL = Regex("^https?://", RegexOption.IGNORE_CASE)
        private val LINE_BREAK = Regex("""\R""")
        private val MARKDOWN_PUNCTUATION = Regex("""\p{Punct}""")
        private val BREAKS_LINK_TARGET = Regex("""[\p{Z}\p{Cc}()<>`\\]""")
    }
}
