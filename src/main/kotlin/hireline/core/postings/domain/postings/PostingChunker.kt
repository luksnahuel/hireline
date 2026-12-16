package hireline.core.postings.domain.postings

class PostingChunker(
    private val maxChars: Int = DEFAULT_MAX_CHARS,
    private val overlapChars: Int = DEFAULT_OVERLAP_CHARS,
) {
    init {
        if (maxChars <= 0) {
            throw InvalidPostingError("Chunk maxChars must be positive: $maxChars")
        }
        if (overlapChars < 0 || overlapChars >= maxChars) {
            throw InvalidPostingError(
                "Chunk overlapChars must be in 0 until $maxChars: $overlapChars",
            )
        }
    }

    fun chunk(title: String, company: String, sections: List<PostingSection>): List<String> {
        val nonBlankSections = sections.mapNotNull(::normalizeSection)
        if (nonBlankSections.isEmpty()) return emptyList()

        val singleChunk = combinedChunkOrNull(title, company, nonBlankSections)
        if (singleChunk != null) return listOf(singleChunk)

        return nonBlankSections.flatMap { section -> chunkSection(title, company, section) }
    }

    private fun normalizeSection(section: PostingSection): PostingSection? {
        val body = section.body.trim()
        if (body.isEmpty()) return null
        val heading = section.heading?.trim()?.takeIf { it.isNotEmpty() }
        return PostingSection(heading, body)
    }

    private fun combinedChunkOrNull(
        title: String,
        company: String,
        sections: List<PostingSection>,
    ): String? {
        val prefix = rawPrefix(title, company, heading = null)
        val combinedBody =
            sections.joinToString(SECTION_SEPARATOR) { section ->
                if (section.heading != null) {
                    "${section.heading}\n${section.body}"
                } else {
                    section.body
                }
            }
        val candidate = "$prefix$SECTION_SEPARATOR$combinedBody"
        return candidate.takeIf { it.length <= maxChars }
    }

    private fun chunkSection(
        title: String,
        company: String,
        section: PostingSection,
    ): List<String> {
        val prefix = budgetedPrefix(rawPrefix(title, company, section.heading))
        val bodyBudget =
            if (prefix.isEmpty()) {
                maxChars
            } else {
                maxChars - prefix.length - SECTION_SEPARATOR.length
            }
        val splitter =
            RecursiveTextSplitter(
                maxChars = bodyBudget,
                overlapChars = minOf(overlapChars, bodyBudget / 2),
            )
        return splitter.split(section.body).map { piece ->
            if (prefix.isEmpty()) piece else "$prefix$SECTION_SEPARATOR$piece"
        }
    }

    private fun rawPrefix(title: String, company: String, heading: String?): String {
        val base = "${title.trim()} — ${company.trim()}"
        return if (heading != null) "$base | $heading" else base
    }

    private fun budgetedPrefix(raw: String): String {
        if (maxChars <= SECTION_SEPARATOR.length + 1) return ""
        val maxPrefixLength = maxOf(0, minOf(maxChars / 2, maxChars - SECTION_SEPARATOR.length - 1))
        if (raw.length <= maxPrefixLength) return raw
        return raw.take(maxPrefixLength).trimEnd()
    }

    companion object {
        const val DEFAULT_MAX_CHARS = 1400
        const val DEFAULT_OVERLAP_CHARS = 180
        private const val SECTION_SEPARATOR = "\n\n"
    }
}
