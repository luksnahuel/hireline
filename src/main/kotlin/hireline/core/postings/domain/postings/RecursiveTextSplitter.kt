package hireline.core.postings.domain.postings

internal class RecursiveTextSplitter(
    private val maxChars: Int,
    private val overlapChars: Int,
) {
    fun split(text: String): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val segments = breakIntoSegments(text, level = 0)
        return packSegments(segments)
    }

    private fun breakIntoSegments(text: String, level: Int): List<Segment> {
        if (text.length <= maxChars || level >= SPLIT_LEVELS.size) {
            return listOf(Segment(text, ""))
        }
        val splitLevel = SPLIT_LEVELS[level]
        val parts = splitLevel.split(text).filter { it.isNotEmpty() }
        if (parts.size <= 1) {
            return breakIntoSegments(text, level + 1)
        }

        val result = mutableListOf<Segment>()
        parts.forEachIndexed { index, part ->
            val joiner = if (index == 0) "" else splitLevel.joiner
            if (part.length <= maxChars) {
                result += Segment(part, joiner)
            } else {
                val subSegments = breakIntoSegments(part, level + 1)
                subSegments.forEachIndexed { subIndex, subSegment ->
                    val effectiveJoiner = if (subIndex == 0) joiner else subSegment.joinerBefore
                    result += Segment(subSegment.text, effectiveJoiner)
                }
            }
        }
        return result
    }

    private fun packSegments(segments: List<Segment>): List<String> {
        val chunks = mutableListOf<String>()
        var current = StringBuilder()

        for (segment in segments) {
            current =
                if (segment.text.length > maxChars) {
                    packOversizedToken(chunks, current, segment)
                } else {
                    packFittingSegment(chunks, current, segment)
                }
        }

        if (current.isNotEmpty()) {
            chunks += current.toString()
        }
        return chunks
    }

    private fun packFittingSegment(
        chunks: MutableList<String>,
        current: StringBuilder,
        segment: Segment,
    ): StringBuilder {
        val joiner = if (current.isEmpty()) "" else segment.joinerBefore
        if (
            current.isNotEmpty() && current.length + joiner.length + segment.text.length > maxChars
        ) {
            val completed = current.toString()
            chunks += completed
            return startNextChunk(completed, segment)
        }
        return current.append(joiner).append(segment.text)
    }

    private fun packOversizedToken(
        chunks: MutableList<String>,
        current: StringBuilder,
        segment: Segment,
    ): StringBuilder {
        val text = segment.text
        var window: StringBuilder
        var offset: Int

        if (current.isEmpty()) {
            window = StringBuilder(text.substring(0, maxChars))
            offset = maxChars
        } else {
            val completed = current.toString()
            chunks += completed
            val joiner = segment.joinerBefore
            val maxAllowedOverlap = minOf(overlapChars, maxChars - joiner.length - 1)
            val overlap =
                if (maxAllowedOverlap > 0) overlapSuffix(completed, maxAllowedOverlap) else ""
            val prefix = if (overlap.isNotEmpty()) "$overlap$joiner" else ""
            val take = maxChars - prefix.length
            window = StringBuilder(maxChars).append(prefix).append(text, 0, take)
            offset = take
        }

        val step = maxOf(1, maxChars - overlapChars)
        while (offset < text.length) {
            val completed = window.toString()
            chunks += completed
            val end = minOf(offset + step, text.length)
            val piece = text.substring(offset, end)
            val maxAllowedOverlap = minOf(overlapChars, maxChars - piece.length)
            val overlap =
                if (maxAllowedOverlap > 0) overlapSuffix(completed, maxAllowedOverlap) else ""
            window = StringBuilder(overlap.length + piece.length).append(overlap).append(piece)
            offset = end
        }
        return window
    }

    private fun startNextChunk(previous: String, nextSegment: Segment): StringBuilder {
        val joiner = nextSegment.joinerBefore
        val maxAllowedOverlap =
            minOf(overlapChars, maxChars - nextSegment.text.length - joiner.length)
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

    private fun overlapSuffix(previous: String, maxLength: Int): String {
        if (previous.length <= maxLength) return previous
        val rawTail = previous.takeLast(maxLength)
        if (previous[previous.length - maxLength - 1].isWhitespace()) {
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
