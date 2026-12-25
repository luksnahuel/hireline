package hireline.core.chat.app.messages

import hireline.platform.llm.TokenStream
import org.slf4j.LoggerFactory

internal class CitedTokens(
    private val tokens: TokenStream,
    private val postings: NumberedPostings,
) : TokenStream {
    private var held = ""
    private var lastWritten: Char? = null

    override fun nextToken(): String? {
        while (true) {
            val token = tokens.nextToken() ?: return releaseHeld()
            val text = held + token
            val holdFrom = UNFINISHED_CITATION.find(text)?.range?.first ?: text.length
            held = text.substring(holdFrom)
            val ready = withLinks(text.substring(0, holdFrom))
            if (ready.isNotEmpty()) {
                lastWritten = ready.last()
                return ready
            }
        }
    }

    override fun close() = tokens.close()

    private fun releaseHeld(): String? = held.ifEmpty { null }.also { held = "" }

    private fun withLinks(text: String): String {
        val written = StringBuilder()
        var copiedUpTo = 0
        for (citation in CITATION.findAll(text)) {
            written.append(text, copiedUpTo, citation.range.first)
            val links = linksFor(citation.groupValues[1])
            if (wouldMakeAnImage(written.lastOrNull() ?: lastWritten, links)) written.append(' ')
            written.append(links)
            copiedUpTo = citation.range.last + 1
        }
        return written.append(text, copiedUpTo, text.length).toString()
    }

    private fun wouldMakeAnImage(preceding: Char?, links: String): Boolean =
        preceding == '!' && links.startsWith('[')

    private fun linksFor(citedNumbers: String): String =
        citedNumbers.split(',').mapNotNull { linkFor(it.trim()) }.joinToString(", ")

    private fun linkFor(citedNumber: String): String? {
        val link = citedNumber.toIntOrNull()?.let(postings::linkFor)
        if (link == null) log.warn("Removed a citation of unknown posting number {}", citedNumber)
        return link
    }

    private val log = LoggerFactory.getLogger(CitedTokens::class.java)

    companion object {
        private val CITATION = Regex("""\[( *[0-9]+(?: *, *[0-9]+)* *)]""")
        private val UNFINISHED_CITATION = Regex("""\[ *(?:[0-9]+ *, *)*(?:[0-9]+ *)?\z""")
    }
}
