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

    private fun withLinks(text: String): String =
        modelTextAndLinks(text).fold("") { written, next ->
            written + separatorBetween(written, next) + next
        }

    private fun modelTextAndLinks(text: String): List<String> {
        val modelText = text.split(CITATION).map { it.replace("![", "! [") }
        val links = CITATION.findAll(text).map { linksFor(it.groupValues[1]) }.toList()
        return modelText.zip(links + "") { before, link -> listOf(before, link) }.flatten()
    }

    private fun separatorBetween(written: String, next: String): String {
        val wouldBecomeImage = (written.lastOrNull() ?: lastWritten) == '!' && next.startsWith('[')
        return if (wouldBecomeImage) " " else ""
    }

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
