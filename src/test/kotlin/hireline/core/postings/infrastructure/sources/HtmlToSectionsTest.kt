package hireline.core.postings.infrastructure.sources

import hireline.core.postings.domain.postings.PostingSection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class HtmlToSectionsTest {
    @Test
    fun `extracts ordered plain-text sections from rich HTML stripping scripts, styles, and entities`() {
        val sections =
            cleaner.extract(
                listOf(
                    "About the project" to
                        "<p>Build Latin America&apos;s real-time&nbsp;&nbsp;settlement core.</p>" +
                            "<script>alert('ignored')</script><style>.hidden{display:none}</style>",
                    "Requisitos técnicos" to
                        "<p><strong>Core stack</strong></p>" +
                            "<ul><li>Kotlin &amp; JVM 25</li><li>PostgreSQL &amp; pgvector</li></ul>" +
                            "<p>Line one<br>Line two</p>",
                    "Responsabilidades" to "<p>Lead architecture reviews.</p>",
                    "Deseables" to "   <p>&nbsp;</p><br>  ",
                    "Beneficios" to "<ul><li>100% remote</li><li>Annual learning budget</li></ul>",
                ),
            )

        assertEquals(
            listOf(
                PostingSection(
                    heading = "About the project",
                    body = "Build Latin America's real-time settlement core.",
                ),
                PostingSection(
                    heading = "Requisitos técnicos",
                    body =
                        "Core stack\n\n" +
                            "- Kotlin & JVM 25\n" +
                            "- PostgreSQL & pgvector\n\n" +
                            "Line one\nLine two",
                ),
                PostingSection(
                    heading = "Responsabilidades",
                    body = "Lead architecture reviews.",
                ),
                PostingSection(
                    heading = "Beneficios",
                    body = "- 100% remote\n- Annual learning budget",
                ),
            ),
            sections,
        )
    }

    @Test
    fun `keeps paragraph-wrapped list items inline with their bullet marker`() {
        val sections =
            cleaner.extract(
                listOf(
                    "Requirements" to
                        "<ul>\n" +
                            "  <li><p>Build <strong>Kotlin</strong> services</p></li>\n" +
                            "  <li>\n    <p>Own PostgreSQL and pgvector tuning</p>\n  </li>\n" +
                            "</ul>" +
                            "<p>Remote across Latin America.</p>",
                ),
            )

        assertEquals(
            listOf(
                PostingSection(
                    heading = "Requirements",
                    body =
                        "- Build Kotlin services\n" +
                            "- Own PostgreSQL and pgvector tuning\n\n" +
                            "Remote across Latin America.",
                ),
            ),
            sections,
        )
    }

    @Test
    fun `normalizes blank headings to null and skips null or tag-only HTML fields`() {
        val sections =
            cleaner.extract(
                listOf(
                    "   " to "<p>Direct body without heading.</p>",
                    "Empty" to null,
                    "Tag only" to "<div><script>x()</script><p>&nbsp;</p></div>",
                ),
            )

        assertEquals(
            listOf(PostingSection(heading = null, body = "Direct body without heading.")),
            sections,
        )
    }

    @Test
    fun `content hash is deterministic across canonical fields and sensitive to text or boundary changes`() {
        val sections =
            listOf(
                PostingSection("About the project", "Core payments platform"),
                PostingSection("Requirements", "5+ years Kotlin"),
            )

        val first = hasher.compute("Senior Kotlin Engineer", "Acme Payments", sections)
        val repeat = hasher.compute("  Senior Kotlin Engineer ", " Acme Payments ", sections)
        val changedTitle = hasher.compute("Staff Kotlin Engineer", "Acme Payments", sections)
        val changedCompany = hasher.compute("Senior Kotlin Engineer", "Horizon Cloud", sections)
        val changedSection =
            hasher.compute(
                "Senior Kotlin Engineer",
                "Acme Payments",
                listOf(
                    PostingSection("About the project", "Core payments platform"),
                    PostingSection("Requirements", "7+ years Kotlin"),
                ),
            )
        val boundaryShiftA = hasher.compute("ab", "c", emptyList())
        val boundaryShiftB = hasher.compute("a", "bc", emptyList())

        assertEquals(64, first.length)
        assertEquals(first, repeat)
        assertNotEquals(first, changedTitle)
        assertNotEquals(first, changedCompany)
        assertNotEquals(first, changedSection)
        assertNotEquals(boundaryShiftA, boundaryShiftB)
    }

    private val cleaner = HtmlToSections()
    private val hasher = PostingContentHash()
}
