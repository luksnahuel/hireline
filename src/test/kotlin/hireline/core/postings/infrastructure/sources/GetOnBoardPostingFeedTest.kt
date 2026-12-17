package hireline.core.postings.infrastructure.sources

import hireline.core.postings.domain.postings.PostingSection
import hireline.platform.errors.UpstreamError
import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.errors.UpstreamTimeoutError
import hireline.testsupport.core.postings.postings.FakeGetOnBoardServer
import hireline.testsupport.core.postings.postings.FakeGetOnBoardServer.JobFixture
import hireline.testsupport.core.postings.postings.PostingExamples
import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GetOnBoardPostingFeedTest {
    @Test
    fun `fetches multiple pages with expand parameters, maps all fields, and stops at total_pages`() {
        val pageOneJob =
            JobFixture(
                id = PostingExamples.EXTERNAL_ID_KOTLIN,
                title = PostingExamples.TITLE_KOTLIN,
                companyName = PostingExamples.COMPANY_ACME,
                publicUrl = PostingExamples.URL_KOTLIN,
                lang = "en",
                publishedAtEpochSeconds = PostingExamples.PUBLISHED_AT.epochSecond,
            )
        val pageTwoJob =
            JobFixture(
                id = PostingExamples.EXTERNAL_ID_PLATFORM,
                title = PostingExamples.TITLE_PLATFORM,
                companyName = PostingExamples.COMPANY_HORIZON,
                publicUrl = PostingExamples.URL_PLATFORM,
                projectsHtml = null,
                desirableHtml = null,
                remote = false,
                remoteModality = null,
                countries = emptyList(),
                lang = "lang_not_specified",
                seniorityLocaleKey = null,
                seniorityName = "Lead",
                modalityLocaleKey = "freelance",
                tags = listOf("kubernetes" to null, "terraform" to "Terraform"),
                minSalary = null,
                maxSalary = null,
                publishedAtEpochSeconds = null,
            )
        server.willReturnPage(jobs = listOf(pageOneJob), page = 1, perPage = 25, totalPages = 2)
        server.willReturnPage(jobs = listOf(pageTwoJob), page = 2, perPage = 25, totalPages = 2)

        val postings = feed(perPage = 25).use { it.fetch("programming", maxPages = 5) }

        assertEquals(2, postings.size)
        val first = postings[0]
        assertEquals("getonboard", first.source)
        assertEquals(PostingExamples.EXTERNAL_ID_KOTLIN, first.externalId)
        assertEquals(PostingExamples.TITLE_KOTLIN, first.title)
        assertEquals(PostingExamples.COMPANY_ACME, first.company)
        assertEquals(PostingExamples.URL_KOTLIN, first.publicUrl)
        assertTrue(first.remote)
        assertEquals("fully_remote", first.remoteModality)
        assertEquals(listOf("AR", "CL", "UY"), first.countries)
        assertEquals("en", first.lang)
        assertEquals("senior", first.seniority)
        assertEquals("full_time", first.modality)
        assertEquals(listOf("Kotlin", "PostgreSQL"), first.tags)
        assertEquals(5500, first.minSalary)
        assertEquals(7500, first.maxSalary)
        assertEquals(PostingExamples.PUBLISHED_AT, first.publishedAt)
        assertEquals(
            listOf(
                PostingSection(
                    "About the project",
                    "Core Latin America payments platform modernization.",
                ),
                PostingSection(
                    "Requirements",
                    "Build resilient Kotlin and PostgreSQL pipelines.",
                ),
                PostingSection(
                    "Responsibilities",
                    "- Design event-driven services\n- Own SLOs",
                ),
                PostingSection(
                    "Nice to have",
                    "Experience with pgvector & distributed systems.",
                ),
                PostingSection(
                    "Benefits",
                    "- 100% remote\n- Learning budget",
                ),
            ),
            first.sections,
        )

        val second = postings[1]
        assertEquals(PostingExamples.EXTERNAL_ID_PLATFORM, second.externalId)
        assertFalse(second.remote)
        assertNull(second.remoteModality)
        assertEquals(emptyList<String>(), second.countries)
        assertNull(second.lang)
        assertEquals("Lead", second.seniority)
        assertEquals("freelance", second.modality)
        assertEquals(listOf("kubernetes", "Terraform"), second.tags)
        assertNull(second.minSalary)
        assertNull(second.maxSalary)
        assertNull(second.publishedAt)

        assertEquals(
            listOf(
                FakeGetOnBoardServer.RecordedRequest(
                    category = "programming",
                    page = 1,
                    perPage = 25,
                    expand = listOf("company", "seniority", "tags", "modality"),
                ),
                FakeGetOnBoardServer.RecordedRequest(
                    category = "programming",
                    page = 2,
                    perPage = 25,
                    expand = listOf("company", "seniority", "tags", "modality"),
                ),
            ),
            server.recordedRequests,
        )
    }

    @Test
    fun `stops paging at maxPages even when total_pages is larger`() {
        server.willReturnPage(
            jobs = listOf(JobFixture(id = "job-page-1")),
            page = 1,
            totalPages = 10,
        )
        server.willReturnPage(
            jobs = listOf(JobFixture(id = "job-page-2")),
            page = 2,
            totalPages = 10,
        )

        val bounded = feed().use { it.fetch("programming", maxPages = 2) }

        assertEquals(listOf("job-page-1", "job-page-2"), bounded.map { it.externalId })
    }

    @Test
    fun `stops paging early when a page returns no jobs or omits meta`() {
        server.willReturnRaw("""{"data":[${JobFixture(id = "job-page-1").toJson()}]}""")
        server.willReturnRaw("""{"data":[]}""")

        val postings = feed().use { it.fetch("design-ux", maxPages = 5) }

        assertEquals(listOf("job-page-1"), postings.map { it.externalId })
    }

    @Test
    fun `contentHash stays identical on metadata changes and changes when title, company, or sections change`() {
        val base = JobFixture(tags = listOf("kotlin" to "Kotlin"), minSalary = 5000)
        val metadataOnly =
            base.copy(
                publicUrl = "https://www.getonbrd.com/jobs/renamed-url",
                tags = listOf("kotlin" to "Kotlin", "kafka" to "Kafka"),
                minSalary = 6500,
                maxSalary = 8500,
                remote = false,
                publishedAtEpochSeconds = Instant.parse("2026-12-16T00:00:00Z").epochSecond,
            )
        val textChanged =
            base.copy(descriptionHtml = "<p>Lead distributed Kotlin &amp; Kafka settlement.</p>")
        val titleChanged = base.copy(title = PostingExamples.TITLE_UPDATED)
        server.willReturnPage(
            jobs = listOf(base, metadataOnly, textChanged, titleChanged),
            page = 1,
            totalPages = 1,
        )

        val postings = feed().use { it.fetch("programming", maxPages = 1) }

        assertEquals(postings[0].contentHash, postings[1].contentHash)
        assertNotEquals(postings[0].contentHash, postings[2].contentHash)
        assertNotEquals(postings[0].contentHash, postings[3].contentHash)
    }

    @ParameterizedTest(name = "{0} retries twice and succeeds")
    @MethodSource("retryableFailures")
    fun `retries transient HTTP failures and returns postings when a later attempt succeeds`(
        stageFailure: (FakeGetOnBoardServer) -> Unit,
    ) {
        stageFailure(server)
        stageFailure(server)
        server.willReturnPage(jobs = listOf(JobFixture()), page = 1, totalPages = 1)

        val postings = feed().use { it.fetch("programming", maxPages = 1) }

        assertEquals(1, postings.size)
        assertEquals(PostingExamples.EXTERNAL_ID_KOTLIN, postings.single().externalId)
    }

    @ParameterizedTest(name = "{0} exhausts retries and throws {1}")
    @MethodSource("retryExhaustionCases")
    fun `exhausting retries throws the classified upstream error without consuming a fourth response`(
        stageFailure: (FakeGetOnBoardServer) -> Unit,
        expectedErrorType: Class<out UpstreamError>,
    ) {
        repeat(3) { stageFailure(server) }
        server.willReturnPage(jobs = listOf(JobFixture()), page = 1, totalPages = 1)

        val error =
            assertThrows<UpstreamError> { feed().use { it.fetch("programming", maxPages = 1) } }

        assertEquals(expectedErrorType, error.javaClass)
        assertTrue(error.isRetryable)
        assertFalse(error.clientMessage.contains(INTERNAL_BODY_SECRET))
    }

    @ParameterizedTest(name = "{0} fails immediately without retrying")
    @MethodSource("nonRetryableFailures")
    fun `fails fast on non-retryable HTTP status or malformed JSON without consuming a recovery response`(
        stageFailure: (FakeGetOnBoardServer) -> Unit,
    ) {
        stageFailure(server)
        server.willReturnPage(jobs = listOf(JobFixture()), page = 1, totalPages = 1)

        val error =
            assertThrows<UpstreamError> { feed().use { it.fetch("programming", maxPages = 1) } }

        assertFalse(error.isRetryable)
        assertFalse(error.clientMessage.contains(INTERNAL_BODY_SECRET))
    }

    @BeforeAll
    fun startServer() {
        server.start()
    }

    @AfterAll
    fun stopServer() {
        server.stop()
    }

    @BeforeEach
    fun resetServer() {
        server.forgetEverything()
    }

    private fun feed(perPage: Int = 100) =
        GetOnBoardPostingFeed(
            baseUrl = server.baseUrl,
            perPage = perPage,
            requestTimeout = Duration.ofMillis(250),
            retryDelays = listOf(Duration.ZERO, Duration.ZERO),
        )

    private val server = FakeGetOnBoardServer()

    companion object {
        private const val INTERNAL_BODY_SECRET = "internal-upstream-stacktrace-token"

        @JvmStatic
        fun retryableFailures() =
            listOf(
                Named.of("429 rate limit") { s: FakeGetOnBoardServer ->
                    s.willFailWith(429, """{"error":"$INTERNAL_BODY_SECRET"}""")
                },
                Named.of("503 service unavailable") { s: FakeGetOnBoardServer ->
                    s.willFailWith(503, """{"error":"$INTERNAL_BODY_SECRET"}""")
                },
                Named.of("HTTP timeout") { s: FakeGetOnBoardServer -> s.willTimeOut() },
                Named.of("dropped connection") { s: FakeGetOnBoardServer ->
                    s.willDropConnection()
                },
            )

        @JvmStatic
        fun retryExhaustionCases() =
            listOf(
                Arguments.of(
                    Named.of("429 rate limit") { s: FakeGetOnBoardServer ->
                        s.willFailWith(429, """{"error":"$INTERNAL_BODY_SECRET"}""")
                    },
                    UpstreamRateLimitedError::class.java,
                ),
                Arguments.of(
                    Named.of("503 service unavailable") { s: FakeGetOnBoardServer ->
                        s.willFailWith(503, """{"error":"$INTERNAL_BODY_SECRET"}""")
                    },
                    UpstreamError::class.java,
                ),
                Arguments.of(
                    Named.of("HTTP timeout") { s: FakeGetOnBoardServer -> s.willTimeOut() },
                    UpstreamTimeoutError::class.java,
                ),
            )

        @JvmStatic
        fun nonRetryableFailures() =
            listOf(
                Named.of("404 unknown category") { s: FakeGetOnBoardServer ->
                    s.willFailWith(404, """{"error":"$INTERNAL_BODY_SECRET"}""")
                },
                Named.of("malformed JSON body") { s: FakeGetOnBoardServer ->
                    s.willReturnRaw("{not valid json $INTERNAL_BODY_SECRET")
                },
            )
    }
}
