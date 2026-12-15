package hireline.core.postings.domain.postings

import hireline.testsupport.core.postings.postings.PostingExamples
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

class PostingChunkerTest {
    @Test
    fun `keeps a short posting as a single combined chunk with base header`() {
        val about =
            "Join our core payments team building reliable Kotlin microservices backed by PostgreSQL."
        val requirements =
            "Five years of JVM backend experience, strong SQL tuning skills, and clear written communication."
        val sections =
            listOf(
                PostingSection("About", about),
                PostingSection("Requirements", requirements),
            )

        val chunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = sections,
            )

        assertEquals(
            listOf(
                "Senior Kotlin Engineer — Acme Payments\n\nAbout\n$about\n\nRequirements\n$requirements",
            ),
            chunks,
        )
    }

    @Test
    fun `emits one chunk per section with section heading prefix when combined posting exceeds maxChars`() {
        val about = paragraph("About our payment infrastructure and ledger architecture", 10)
        val requirements =
            paragraph("Required experience with Kotlin, Postgres, and distributed systems", 10)
        val benefits =
            paragraph(
                "Remote-first engineering benefits, equipment budget, and learning stipend",
                10,
            )
        val sections =
            listOf(
                PostingSection("About", about),
                PostingSection("Requirements", requirements),
                PostingSection("Benefits", benefits),
            )

        val chunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = sections,
            )

        assertEquals(3, chunks.size)
        assertTrue(chunks[0].startsWith("Senior Kotlin Engineer — Acme Payments | About\n\n"))
        assertTrue(
            chunks[1].startsWith("Senior Kotlin Engineer — Acme Payments | Requirements\n\n"),
        )
        assertTrue(chunks[2].startsWith("Senior Kotlin Engineer — Acme Payments | Benefits\n\n"))
        assertTrue(chunks.all { it.length <= chunker.maxChars })
    }

    @Test
    fun `omits pipe separator from prefix when a section has no heading`() {
        val intro = paragraph("Opening overview of the distributed billing platform", 15)
        val requirements =
            paragraph("Deep knowledge of PostgreSQL indexing and Kotlin coroutines", 15)
        val sections =
            listOf(
                PostingSection(null, intro),
                PostingSection("Requirements", requirements),
            )

        val chunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = sections,
            )

        assertEquals(2, chunks.size)
        assertTrue(chunks[0].startsWith("Senior Kotlin Engineer — Acme Payments\n\n"))
        assertFalse(chunks[0].substringBefore("\n\n").contains(" | "))
        assertTrue(
            chunks[1].startsWith("Senior Kotlin Engineer — Acme Payments | Requirements\n\n"),
        )
    }

    @Test
    fun `skips blank sections and returns empty list when every section is blank`() {
        val mixed =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections =
                    listOf(
                        PostingSection("Empty", ""),
                        PostingSection("Whitespace", "  \n\t "),
                        PostingSection("About", PostingExamples.DESCRIPTION_KOTLIN),
                    ),
            )
        val allBlank =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections =
                    listOf(
                        PostingSection("Empty", ""),
                        PostingSection("Whitespace", "  \n "),
                    ),
            )

        assertEquals(1, mixed.size)
        assertTrue(mixed.single().contains(PostingExamples.DESCRIPTION_KOTLIN))
        assertEquals(emptyList<String>(), allBlank)
    }

    @Test
    fun `splits a 5000-char multi-paragraph section respecting maxChars and keeping prefix on every chunk`() {
        val paragraphs =
            (1..20).map { index ->
                "Paragraph $index: " +
                    "We design fault-tolerant Kotlin payment workflows with strict idempotency and clear Postgres schemas. "
                        .repeat(2)
                        .trim()
            }
        val body = paragraphs.joinToString("\n\n")
        assertTrue(body.length > 4000)

        val chunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("Responsibilities", body)),
            )

        val expectedPrefix = "Senior Kotlin Engineer — Acme Payments | Responsibilities\n\n"
        assertTrue(chunks.size >= 4, "Expected at least 4 chunks, got ${chunks.size}")
        chunks.forEach { chunk ->
            assertTrue(chunk.length <= chunker.maxChars, "Chunk exceeded maxChars: ${chunk.length}")
            assertTrue(
                chunk.startsWith(expectedPrefix),
                "Missing prefix on chunk: ${chunk.take(80)}",
            )
        }
        paragraphs.forEach { para ->
            assertTrue(chunks.any { it.contains(para) }, "Missing paragraph: ${para.take(40)}")
        }
    }

    @ParameterizedTest(name = "falls back to {0} without exceeding maxChars or losing content")
    @MethodSource("oversizedSingleParagraphFallbacks")
    fun `recursively splits oversized paragraphs down to lines, sentences, words, and hard splits`(
        body: String,
        markers: List<String>,
    ) {
        val chunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("Details", body)),
            )

        assertTrue(chunks.size >= 2, "Expected multiple chunks, got ${chunks.size}")
        chunks.forEach { chunk ->
            assertTrue(chunk.length <= chunker.maxChars, "Chunk exceeded maxChars: ${chunk.length}")
        }
        markers.forEach { marker ->
            assertTrue(chunks.any { it.contains(marker) }, "Lost marker '$marker' during chunking")
        }
    }

    @Test
    fun `consecutive pieces of a split section start with up to overlapChars from the end of the previous piece`() {
        val sentences =
            (1..45).map { index ->
                "Sentence $index covers Kotlin backend reliability, Postgres query plans, and clean domain boundaries."
            }
        val body = sentences.joinToString(" ")
        val expectedPrefix = "Senior Kotlin Engineer — Acme Payments | Architecture\n\n"

        val chunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("Architecture", body)),
            )

        assertTrue(chunks.size >= 3, "Expected at least 3 chunks, got ${chunks.size}")
        val bodies = chunks.map { it.removePrefix(expectedPrefix) }
        for (i in 0 until bodies.lastIndex) {
            val previous = bodies[i]
            val next = bodies[i + 1]
            val overlapLength = longestSuffixPrefixOverlap(previous, next, chunker.overlapChars)
            assertTrue(
                overlapLength in 1..chunker.overlapChars,
                "Expected overlap in 1..${chunker.overlapChars} between chunks $i and ${i + 1}, got $overlapLength",
            )
        }
    }

    @Test
    fun `caps an oversized 2000-char title so every chunk stays within maxChars and includes body text`() {
        val giantTitle = "Senior Kotlin Distributed Systems Engineer ".repeat(50).trim()
        assertTrue(giantTitle.length > 2000)
        val body =
            (1..20).joinToString("\n\n") { index ->
                "Body marker $index: build reliable ledger services with PostgreSQL and Kotlin."
            }

        val chunks =
            chunker.chunk(
                title = giantTitle,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("About", body)),
            )

        assertTrue(chunks.size >= 2)
        chunks.forEach { chunk ->
            assertTrue(chunk.length <= chunker.maxChars, "Chunk exceeded maxChars: ${chunk.length}")
            assertTrue(chunk.contains("Body marker"), "Chunk must contain body text")
        }
        assertTrue(chunks.any { it.contains("Body marker 20:") })
    }

    @Test
    fun `finishes cleanly and honors maxChars with a tiny chunker whose overlap is near maxChars`() {
        val tinyChunker = PostingChunker(maxChars = 60, overlapChars = 50)
        val body =
            "Kotlin backend engineer working on PostgreSQL indexing, distributed messaging, and reliable HTTP APIs across Latin America."

        val chunks =
            tinyChunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("About", body)),
            )

        assertTrue(chunks.isNotEmpty())
        chunks.forEach { chunk ->
            assertTrue(chunk.length <= 60, "Chunk exceeded 60 chars: ${chunk.length}")
        }
        assertTrue(chunks.any { it.contains("Latin") && it.contains("America.") })
    }

    private val chunker = PostingChunker()

    private fun longestSuffixPrefixOverlap(previous: String, next: String, maxOverlap: Int): Int {
        val upper = minOf(maxOverlap, previous.length, next.length)
        for (len in upper downTo 1) {
            if (next.startsWith(previous.takeLast(len))) return len
        }
        return 0
    }

    companion object {
        private fun paragraph(seed: String, repetitions: Int): String =
            (1..repetitions).joinToString(" ") { index -> "$seed #$index." }

        @JvmStatic
        fun oversizedSingleParagraphFallbacks(): List<Arguments> {
            val lines =
                (1..45).map { index ->
                    "Line-$index: engineer maintains Postgres partitioning and Kotlin ingestion services"
                }
            val sentences =
                (1..40).map { index ->
                    "Sentence-$index explains how hireline indexes structured technical postings cleanly."
                }
            val words = (1..360).map { index -> "token$index" }
            val unbroken = buildString {
                repeat(400) { index -> append("x%04dxxxxx".format(index)) }
            }

            return listOf(
                Arguments.of(
                    Named.of("line breaks", lines.joinToString("\n")),
                    listOf("Line-1:", "Line-22:", "Line-45:"),
                ),
                Arguments.of(
                    Named.of("sentence boundaries", sentences.joinToString(" ")),
                    listOf("Sentence-1 ", "Sentence-20 ", "Sentence-40 "),
                ),
                Arguments.of(
                    Named.of("whitespace boundaries", words.joinToString(" ")),
                    listOf("token1", "token180", "token360"),
                ),
                Arguments.of(
                    Named.of("hard character split", unbroken),
                    listOf("x0000", "x0200", "x0399"),
                ),
            )
        }
    }
}
