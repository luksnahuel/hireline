package hireline.core.postings.infrastructure.sources

import hireline.core.postings.domain.postings.PostingSection
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

class HtmlToSections {
    fun extract(fields: List<Pair<String?, String?>>): List<PostingSection> =
        fields.mapNotNull { (rawHeading, rawHtml) ->
            val body = clean(rawHtml)
            if (body.isEmpty()) return@mapNotNull null
            val heading = cleanInline(rawHeading)
            PostingSection(heading = heading, body = body)
        }

    fun clean(rawHtml: String?): String {
        if (rawHtml.isNullOrBlank()) return ""
        val document = Jsoup.parseBodyFragment(rawHtml)
        document.select(IGNORED_TAGS).remove()
        val buffer = StringBuilder()
        appendChildren(document.body(), buffer, inListItem = false)
        return normalize(buffer.toString())
    }

    private fun cleanInline(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned =
            Jsoup.parseBodyFragment(raw)
                .text()
                .replace(NBSP, ' ')
                .replace(HORIZONTAL_SPACE, " ")
                .trim()
        return cleaned.takeIf { it.isNotEmpty() }
    }

    private fun appendChildren(parent: Element, out: StringBuilder, inListItem: Boolean) {
        for (child in parent.childNodes()) {
            appendNode(child, out, inListItem)
        }
    }

    private fun appendNode(node: Node, out: StringBuilder, inListItem: Boolean) {
        when (node) {
            is TextNode -> {
                if (
                    node.isBlank && (out.isEmpty() || out.last() == '\n' || endsWithListBullet(out))
                ) {
                    return
                }
                out.append(node.text())
            }
            is Element -> appendElement(node, out, inListItem)
        }
    }

    private fun appendElement(element: Element, out: StringBuilder, inListItem: Boolean) {
        val tag = element.normalName()
        when {
            tag == "br" -> out.append('\n')
            tag == "li" -> {
                ensureLineBreak(out)
                out.append(LIST_BULLET)
                appendChildren(element, out, inListItem = true)
                ensureLineBreak(out)
            }
            tag in PARAGRAPH_TAGS -> {
                if (inListItem) {
                    if (!endsWithListBullet(out)) ensureLineBreak(out)
                    appendChildren(element, out, inListItem = true)
                    ensureLineBreak(out)
                } else {
                    ensureBlankLine(out)
                    appendChildren(element, out, inListItem = false)
                    ensureBlankLine(out)
                }
            }
            else -> appendChildren(element, out, inListItem)
        }
    }

    private fun ensureLineBreak(out: StringBuilder) {
        if (out.isNotEmpty() && out.last() != '\n') {
            out.append('\n')
        }
    }

    private fun ensureBlankLine(out: StringBuilder) {
        if (out.isEmpty() || endsWithListBullet(out)) return
        when {
            out.endsWith("\n\n") -> Unit
            out.endsWith("\n") -> out.append('\n')
            else -> out.append("\n\n")
        }
    }

    private fun endsWithListBullet(out: StringBuilder): Boolean {
        if (!out.endsWith(LIST_BULLET)) return false
        val beforeBulletIndex = out.length - LIST_BULLET.length - 1
        return beforeBulletIndex < 0 || out[beforeBulletIndex] == '\n'
    }

    private fun normalize(raw: String): String =
        raw.replace(NBSP, ' ')
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .joinToString("\n") { line -> line.replace(HORIZONTAL_SPACE, " ").trim() }
            .replace(EXCESS_BLANK_LINES, "\n\n")
            .trim()

    companion object {
        private const val IGNORED_TAGS = "script, style, noscript"
        private const val LIST_BULLET = "- "
        private const val NBSP = '\u00A0'
        private val HORIZONTAL_SPACE = Regex("""[ \t]+""")
        private val EXCESS_BLANK_LINES = Regex("""\n{3,}""")
        private val PARAGRAPH_TAGS =
            setOf(
                "p",
                "div",
                "ul",
                "ol",
                "h1",
                "h2",
                "h3",
                "h4",
                "h5",
                "h6",
                "blockquote",
                "pre",
                "section",
                "article",
                "hr",
            )
    }
}
