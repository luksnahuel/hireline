package hireline.core.postings.domain.postings

import hireline.testsupport.core.postings.postings.PostingExamples
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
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
    fun `keeps a short posting with a null heading as a single combined chunk without extra heading lines`() {
        val intro = "Build reliable Kotlin settlement pipelines backed by PostgreSQL."
        val requirements = "Strong SQL indexing and HTTP API design experience."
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

        assertEquals(
            listOf(
                "Senior Kotlin Engineer — Acme Payments\n\n$intro\n\nRequirements\n$requirements",
            ),
            chunks,
        )
    }

    @Test
    fun `normalizes whitespace-only headings to null in both combined and multi-chunk postings`() {
        val shortIntro = "Design Kotlin ledger services backed by PostgreSQL."
        val longIntro = paragraph("Opening overview of the distributed billing platform", 15)
        val longRequirements =
            paragraph("Deep knowledge of PostgreSQL indexing and Kotlin coroutines", 15)

        val shortChunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("  \t\n ", shortIntro)),
            )
        val splitChunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections =
                    listOf(
                        PostingSection("   \t ", longIntro),
                        PostingSection("Requirements", longRequirements),
                    ),
            )

        assertEquals(listOf("Senior Kotlin Engineer — Acme Payments\n\n$shortIntro"), shortChunks)
        assertEquals(2, splitChunks.size)
        assertTrue(splitChunks[0].startsWith("Senior Kotlin Engineer — Acme Payments\n\n"))
        assertFalse(splitChunks[0].substringBefore("\n\n").contains(" | "))
        assertTrue(
            splitChunks[1].startsWith("Senior Kotlin Engineer — Acme Payments | Requirements\n\n"),
        )
    }

    @Test
    fun `keeps a posting at the exact maxChars boundary as one chunk and splits when one char longer`() {
        val boundedChunker = PostingChunker(maxChars = 120, overlapChars = 20)
        val header = "Senior Kotlin Engineer — Acme Payments\n\nAbout\n"
        val exactBody =
            "Kotlin microservices with Postgres. ".repeat(3).take(120 - header.length).trimEnd()
        val paddedExactBody = exactBody + "a".repeat(120 - header.length - exactBody.length)
        val expectedSingle = "$header$paddedExactBody"
        assertEquals(120, expectedSingle.length)

        val exactChunks =
            boundedChunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("About", paddedExactBody)),
            )
        val overflowChunks =
            boundedChunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("About", "$paddedExactBody x")),
            )

        assertEquals(listOf(expectedSingle), exactChunks)
        assertTrue(overflowChunks.size >= 2)
        assertTrue(overflowChunks.all { it.length <= 120 })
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
        assertTrue(chunks.all { it.length <= DEFAULT_MAX_CHARS })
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
    fun `splits a 5000-char multi-paragraph section respecting maxChars and keeping paragraphs in order`() {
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
            assertTrue(
                chunk.length <= DEFAULT_MAX_CHARS,
                "Chunk exceeded maxChars: ${chunk.length}",
            )
            assertTrue(
                chunk.startsWith(expectedPrefix),
                "Missing prefix on chunk: ${chunk.take(80)}",
            )
        }
        assertTrue(chunks.first().contains(paragraphs.first()))
        assertTrue(chunks.last().contains(paragraphs.last()))
        var lastIndex = 0
        paragraphs.forEach { para ->
            val foundIndex = chunks.indexOfFirst { it.contains(para) }
            assertTrue(
                foundIndex >= lastIndex,
                "Expected '${para.take(20)}' at chunk >= $lastIndex, got $foundIndex",
            )
            lastIndex = foundIndex
        }
    }

    @ParameterizedTest(name = "falls back to {0} without exceeding maxChars or losing order")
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
            assertTrue(
                chunk.length <= DEFAULT_MAX_CHARS,
                "Chunk exceeded maxChars: ${chunk.length}",
            )
        }
        val markerIndices = markers.map { marker -> chunks.indexOfFirst { it.contains(marker) } }
        assertTrue(markerIndices.all { it >= 0 }, "Lost a marker: $markerIndices")
        assertEquals(0, markerIndices.first())
        assertEquals(chunks.lastIndex, markerIndices.last())
        assertEquals(markerIndices.sorted(), markerIndices)
    }

    @Test
    fun `hard-splitting an unbroken token preserves exact overlap and zero dropped characters across every piece`() {
        val unbroken = buildString {
            repeat(400) { index -> append("x%04dxxxxx".format(index)) }
        }
        val expectedPrefix = "Senior Kotlin Engineer — Acme Payments | Details\n\n"

        val chunks =
            chunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("Details", unbroken)),
            )

        assertTrue(chunks.size >= 3, "Expected at least 3 chunks, got ${chunks.size}")
        chunks.forEach { chunk ->
            assertTrue(
                chunk.length <= DEFAULT_MAX_CHARS,
                "Chunk exceeded maxChars: ${chunk.length}",
            )
            assertTrue(chunk.startsWith(expectedPrefix))
        }
        val bodies = chunks.map { it.removePrefix(expectedPrefix) }
        for (i in 0 until bodies.lastIndex) {
            val expectedOverlap = bodies[i].takeLast(DEFAULT_OVERLAP_CHARS)
            assertTrue(
                bodies[i + 1].startsWith(expectedOverlap),
                "Expected chunk ${i + 1} to start with last $DEFAULT_OVERLAP_CHARS chars of chunk $i",
            )
        }
        val reconstructed =
            bodies.first() + bodies.drop(1).joinToString("") { it.drop(DEFAULT_OVERLAP_CHARS) }
        assertEquals(unbroken, reconstructed)
    }

    @Test
    fun `flushes preceding text and preserves overlap and every character when followed by an oversized unbroken token`() {
        val boundedChunker = PostingChunker(maxChars = 160, overlapChars = 25)
        val intro = "Verify payment webhook signatures using the shared secret token below:"
        val unbrokenToken = buildString {
            repeat(25) { index -> append("k%02dxxxxxxx".format(index)) }
        }
        val body = "$intro $unbrokenToken"
        val expectedPrefix = "Senior Kotlin Engineer — Acme Payments | Details\n\n"

        val chunks =
            boundedChunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("Details", body)),
            )

        assertTrue(chunks.size >= 4, "Expected at least 4 chunks, got ${chunks.size}")
        chunks.forEach { chunk ->
            assertTrue(chunk.length <= 160, "Chunk exceeded 160 chars: ${chunk.length}")
            assertTrue(chunk.startsWith(expectedPrefix))
        }
        val bodies = chunks.map { it.removePrefix(expectedPrefix) }
        assertEquals(intro, bodies.first())
        val introOverlap = longestSuffixPrefixOverlap(bodies[0], bodies[1], 25)
        assertTrue(introOverlap in 1..25, "Expected overlap in 1..25, got $introOverlap")
        for (i in 1 until bodies.lastIndex) {
            val expectedOverlap = bodies[i].takeLast(25)
            assertTrue(
                bodies[i + 1].startsWith(expectedOverlap),
                "Expected chunk ${i + 1} to start with last 25 chars of chunk $i",
            )
        }
        val reconstructed =
            bodies[0] +
                bodies[1].drop(introOverlap) +
                bodies.drop(2).joinToString("") { it.drop(25) }
        assertEquals(body, reconstructed)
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
            val overlapLength = longestSuffixPrefixOverlap(previous, next, DEFAULT_OVERLAP_CHARS)
            assertTrue(
                overlapLength in 1..DEFAULT_OVERLAP_CHARS,
                "Expected overlap in 1..$DEFAULT_OVERLAP_CHARS between chunks $i and ${i + 1}, got $overlapLength",
            )
        }
    }

    @Test
    fun `snaps overlap to a word boundary instead of starting mid-word when whitespace is available`() {
        val wordBoundaryChunker = PostingChunker(maxChars = 200, overlapChars = 25)
        val body =
            (1..12).joinToString(" ") { index ->
                "Service$index runs Kotlin ledger jobs."
            }
        val expectedPrefix = "Senior Kotlin Engineer — Acme Payments | Architecture\n\n"

        val chunks =
            wordBoundaryChunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("Architecture", body)),
            )

        assertTrue(chunks.size >= 3, "Expected at least 3 chunks, got ${chunks.size}")
        val bodies = chunks.map { it.removePrefix(expectedPrefix) }
        for (i in 0 until bodies.lastIndex) {
            val previous = bodies[i]
            val next = bodies[i + 1]
            val overlapLength = longestSuffixPrefixOverlap(previous, next, 25)
            assertTrue(overlapLength in 1..25, "Expected overlap in 1..25, got $overlapLength")
            if (overlapLength < previous.length) {
                val charBeforeOverlap = previous[previous.length - overlapLength - 1]
                assertTrue(
                    charBeforeOverlap.isWhitespace(),
                    "Expected overlap to start on word boundary, preceded by '$charBeforeOverlap'",
                )
            }
        }
    }

    @Test
    fun `produces non-overlapping contiguous chunks when overlapChars is zero`() {
        val noOverlapChunker = PostingChunker(maxChars = 220, overlapChars = 0)
        val sentences =
            (1..12).map { index ->
                "Sentence $index builds deterministic Kotlin payment pipelines on PostgreSQL."
            }
        val body = sentences.joinToString(" ")
        val expectedPrefix = "Senior Kotlin Engineer — Acme Payments | Architecture\n\n"

        val chunks =
            noOverlapChunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("Architecture", body)),
            )

        assertTrue(chunks.size >= 3, "Expected at least 3 chunks, got ${chunks.size}")
        chunks.forEach { chunk ->
            assertTrue(chunk.length <= 220, "Chunk exceeded 220 chars: ${chunk.length}")
            assertTrue(chunk.startsWith(expectedPrefix))
        }
        val bodies = chunks.map { it.removePrefix(expectedPrefix) }
        assertEquals(body, bodies.joinToString(" "))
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
            assertTrue(
                chunk.length <= DEFAULT_MAX_CHARS,
                "Chunk exceeded maxChars: ${chunk.length}",
            )
            assertTrue(chunk.contains("Body marker"), "Chunk must contain body text")
        }
        assertTrue(chunks.first().contains("Body marker 1:"))
        assertTrue(chunks.last().contains("Body marker 20:"))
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
        assertTrue(chunks.first().contains("Kotlin"))
        assertTrue(chunks.last().contains("Latin") && chunks.last().contains("America."))
    }

    @Test
    fun `drops the header prefix when maxChars leaves no room for a header and separator`() {
        val ultraTinyChunker = PostingChunker(maxChars = 3, overlapChars = 0)

        val chunks =
            ultraTinyChunker.chunk(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                sections = listOf(PostingSection("About", "Kotlin SQL")),
            )

        assertEquals(listOf("Kot", "lin", "SQL"), chunks)
        assertTrue(chunks.all { it.length <= 3 })
    }

    @ParameterizedTest(name = "rejects {0}")
    @MethodSource("invalidChunkerConfigs")
    fun `rejects invalid maxChars or overlapChars configurations with InvalidPostingError`(
        maxChars: Int,
        overlapChars: Int,
    ) {
        assertThrows<InvalidPostingError> { PostingChunker(maxChars, overlapChars) }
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
        private const val DEFAULT_MAX_CHARS = 1400
        private const val DEFAULT_OVERLAP_CHARS = 180

        private fun paragraph(seed: String, repetitions: Int): String =
            (1..repetitions).joinToString(" ") { index -> "$seed #$index." }

        @JvmStatic
        fun invalidChunkerConfigs(): List<Arguments> =
            listOf(
                Arguments.of(Named.of("zero maxChars", 0), 0),
                Arguments.of(Named.of("negative maxChars", -10), 0),
                Arguments.of(Named.of("negative overlapChars", 100), -1),
                Arguments.of(Named.of("overlapChars equal to maxChars", 100), 100),
                Arguments.of(Named.of("overlapChars greater than maxChars", 100), 150),
            )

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
