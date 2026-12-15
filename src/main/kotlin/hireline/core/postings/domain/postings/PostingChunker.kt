package hireline.core.postings.domain.postings

class PostingChunker(
    val maxChars: Int = DEFAULT_MAX_CHARS,
    val overlapChars: Int = DEFAULT_OVERLAP_CHARS,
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
        val nonBlankSections = sections.mapNotNull { section ->
            val body = section.body.trim()
            if (body.isEmpty()) {
                null
            } else {
                PostingSection(section.heading?.trim()?.takeIf { it.isNotEmpty() }, body)
            }
        }
        if (nonBlankSections.isEmpty()) return emptyList()

        val singleChunk = combinedChunkOrNull(title, company, nonBlankSections)
        if (singleChunk != null) return listOf(singleChunk)

        return nonBlankSections.flatMap { section -> chunkSection(title, company, section) }
    }

    private fun combinedChunkOrNull(
        title: String,
        company: String,
        sections: List<PostingSection>,
    ): String? {
        val prefix = rawPrefix(title, company, heading = null)
        val combinedBody =
            sections.joinToString(PARAGRAPH_SEPARATOR) { section ->
                if (section.heading != null) {
                    "${section.heading}\n${section.body}"
                } else {
                    section.body
                }
            }
        val candidate = "$prefix$PREFIX_SEPARATOR$combinedBody"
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
                maxChars - prefix.length - PREFIX_SEPARATOR.length
            }
        val effectiveOverlap = minOf(overlapChars, bodyBudget / 2)
        val pieces = splitWithOverlap(section.body, bodyBudget, effectiveOverlap)
        return pieces.map { piece ->
            if (prefix.isEmpty()) piece else "$prefix$PREFIX_SEPARATOR$piece"
        }
    }

    private fun rawPrefix(title: String, company: String, heading: String?): String {
        val base = "${title.trim()} — ${company.trim()}"
        return if (heading != null) "$base | $heading" else base
    }

    private fun budgetedPrefix(raw: String): String {
        if (maxChars <= PREFIX_SEPARATOR.length + 1) return ""
        val maxPrefixLength = maxOf(0, minOf(maxChars / 2, maxChars - PREFIX_SEPARATOR.length - 1))
        if (raw.length <= maxPrefixLength) return raw
        return raw.take(maxPrefixLength).trimEnd()
    }

    private fun splitWithOverlap(
        text: String,
        bodyBudget: Int,
        effectiveOverlap: Int,
    ): List<String> {
        if (text.length <= bodyBudget) return listOf(text)
        val segments = breakIntoFittingSegments(text, bodyBudget, effectiveOverlap, level = 0)
        return packSegments(segments, bodyBudget, effectiveOverlap)
    }

    private fun breakIntoFittingSegments(
        text: String,
        bodyBudget: Int,
        effectiveOverlap: Int,
        level: Int,
    ): List<Segment> {
        if (text.length <= bodyBudget) return listOf(Segment(text, ""))
        if (level >= SPLIT_LEVELS.size) {
            return hardSplit(text, bodyBudget, effectiveOverlap)
        }
        val splitLevel = SPLIT_LEVELS[level]
        val parts = splitLevel.split(text).filter { it.isNotEmpty() }
        if (parts.size <= 1) {
            return breakIntoFittingSegments(text, bodyBudget, effectiveOverlap, level + 1)
        }

        val result = mutableListOf<Segment>()
        parts.forEachIndexed { index, part ->
            val joiner = if (index == 0) "" else splitLevel.joiner
            if (part.length <= bodyBudget) {
                result += Segment(part, joiner)
            } else {
                val subSegments =
                    breakIntoFittingSegments(part, bodyBudget, effectiveOverlap, level + 1)
                subSegments.forEachIndexed { subIndex, subSegment ->
                    val effectiveJoiner = if (subIndex == 0) joiner else subSegment.joinerBefore
                    result += Segment(subSegment.text, effectiveJoiner)
                }
            }
        }
        return result
    }

    private fun hardSplit(text: String, bodyBudget: Int, effectiveOverlap: Int): List<Segment> {
        val step = maxOf(1, bodyBudget - effectiveOverlap)
        val segments = mutableListOf<Segment>()
        var offset = 0
        var size = bodyBudget
        while (offset < text.length) {
            val end = minOf(offset + size, text.length)
            segments += Segment(text.substring(offset, end), "")
            offset = end
            size = step
        }
        return segments
    }

    private fun packSegments(
        segments: List<Segment>,
        bodyBudget: Int,
        effectiveOverlap: Int,
    ): List<String> {
        val chunks = mutableListOf<String>()
        var current = StringBuilder()

        for (segment in segments) {
            val joiner = if (current.isEmpty()) "" else segment.joinerBefore
            if (
                current.isNotEmpty() &&
                    current.length + joiner.length + segment.text.length > bodyBudget
            ) {
                val completed = current.toString()
                chunks += completed
                current = startNextChunk(completed, segment, bodyBudget, effectiveOverlap)
            } else {
                current.append(joiner).append(segment.text)
            }
        }

        if (current.isNotEmpty()) {
            chunks += current.toString()
        }
        return chunks
    }

    private fun startNextChunk(
        previous: String,
        nextSegment: Segment,
        bodyBudget: Int,
        effectiveOverlap: Int,
    ): StringBuilder {
        val joiner = nextSegment.joinerBefore
        val maxAllowedOverlap =
            minOf(effectiveOverlap, bodyBudget - nextSegment.text.length - joiner.length)
        if (maxAllowedOverlap <= 0) {
            return StringBuilder(nextSegment.text)
        }
        val overlap = overlapSuffix(previous, maxAllowedOverlap)
        return StringBuilder(overlap.length + joiner.length + nextSegment.text.length).apply {
            append(overlap)
            if (overlap.isNotEmpty()) append(joiner)
            append(nextSegment.text)
        }
    }

    private fun overlapSuffix(previous: String, maxChars: Int): String {
        if (previous.length <= maxChars) return previous
        val rawTail = previous.takeLast(maxChars)
        if (previous[previous.length - maxChars - 1].isWhitespace()) {
            val trimmed = rawTail.trimStart()
            if (trimmed.isNotEmpty()) return trimmed
        }
        val boundary = rawTail.indexOfFirst { it.isWhitespace() }
        if (boundary in 0 until rawTail.length - 1) {
            val trimmed = rawTail.substring(boundary).trimStart()
            if (trimmed.isNotEmpty()) return trimmed
        }
        return rawTail
    }

    private class Segment(val text: String, val joinerBefore: String)

    private class SplitLevel(val joiner: String, val split: (String) -> List<String>)

    companion object {
        const val DEFAULT_MAX_CHARS = 1400
        const val DEFAULT_OVERLAP_CHARS = 180
        private const val PARAGRAPH_SEPARATOR = "\n\n"
        private const val PREFIX_SEPARATOR = "\n\n"
        private val PARAGRAPH_REGEX = Regex("""\r?\n\s*\r?\n+""")
        private val LINE_REGEX = Regex("""\r?\n+""")
        private val SENTENCE_REGEX = Regex("""(?<=[.!?])\s+""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val SPLIT_LEVELS =
            listOf(
                SplitLevel("\n\n") { text -> text.split(PARAGRAPH_REGEX).map(String::trim) },
                SplitLevel("\n") { text -> text.split(LINE_REGEX).map(String::trim) },
                SplitLevel(" ") { text -> text.split(SENTENCE_REGEX).map(String::trim) },
                SplitLevel(" ") { text -> text.split(WHITESPACE_REGEX).map(String::trim) },
            )
    }
}
