package hireline.core.postings.infrastructure.sources

import hireline.core.postings.domain.postings.PostingSection
import hireline.platform.errors.UpstreamError
import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.errors.UpstreamTimeoutError
import hireline.testsupport.core.postings.postings.FakeGetOnBoardServer
import hireline.testsupport.core.postings.postings.GetOnBoardJobBuilder
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.core.postings.postings.getOnBoardJob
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
class GetOnBoardClientTest {
    @Test
    fun `requests each page with expand parameters and maps all fields`() {
        val pageOneJob = getOnBoardJob {
            id(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_KOTLIN)
            company(PostingExamples.COMPANY_ACME)
            publicUrl(PostingExamples.URL_KOTLIN)
            projects("<p>Core Latin America payments platform modernization.</p>")
            description(
                "Requirements",
                "<p>Build resilient <strong>Kotlin</strong> and PostgreSQL pipelines.</p>",
            )
            functions(
                "Responsibilities",
                "<ul><li>Design event-driven services</li><li>Own SLOs</li></ul>",
            )
            desirable(
                "Nice to have",
                "<p>Experience with pgvector &amp; distributed systems.</p>",
            )
            benefits("Benefits", "<ul><li>100% remote</li><li>Learning budget</li></ul>")
            remote(true)
            remoteModality("fully_remote")
            countries("AR", "CL", "UY")
            lang("en")
            seniority(localeKey = "senior", name = "Senior")
            modality(localeKey = "full_time", name = "Full Time")
            tags("kotlin" to "Kotlin", "postgresql" to "PostgreSQL")
            minSalary(5500)
            maxSalary(7500)
            publishedAt(PostingExamples.PUBLISHED_AT)
        }
        val pageTwoJob = getOnBoardJob {
            id(PostingExamples.EXTERNAL_ID_PLATFORM)
            projects(null)
            description("Requirements", "<p>Own Kubernetes clusters.</p>")
            desirable("Nice to have", html = null)
            remote(false)
            remoteModality(null)
            countries()
            lang("lang_not_specified")
            seniority(localeKey = null, name = "Lead")
            modality(localeKey = "freelance", name = "Freelance")
            tags("kubernetes" to null, "terraform" to "Terraform")
            minSalary(null)
            maxSalary(null)
            publishedAt(null)
        }
        server.willReturnPage(jobs = listOf(pageOneJob), page = 1, perPage = 25, totalPages = 2)
        server.willReturnPage(jobs = listOf(pageTwoJob), page = 2, perPage = 25, totalPages = 2)

        val (pageOne, pageTwo) =
            client(perPage = 25).use {
                it.fetchPage("programming", page = 1) to it.fetchPage("programming", page = 2)
            }

        assertEquals(2, pageOne.totalPages)
        val first = pageOne.postings.single()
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

        assertEquals(2, pageTwo.totalPages)
        val second = pageTwo.postings.single()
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
            listOf(PostingSection("Requirements", "Own Kubernetes clusters.")),
            second.sections,
        )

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
    fun `a page with jobs but no meta leaves the page count open`() {
        server.willReturnRaw("""{"data":[${getOnBoardJob { id("job-page-1") }}]}""")

        val page = client().use { it.fetchPage("design-ux", page = 1) }

        assertEquals(listOf("job-page-1"), page.postings.map { it.externalId })
        assertEquals(Int.MAX_VALUE, page.totalPages)
    }

    @Test
    fun `a page with neither jobs nor meta has no postings and no further pages`() {
        server.willReturnRaw("""{"data":[]}""")

        val page = client().use { it.fetchPage("design-ux", page = 1) }

        assertEquals(GetOnBoardPage(postings = emptyList(), totalPages = 0), page)
    }

    @Test
    fun `contentHash stays identical on metadata changes and changes when title, company, or sections change`() {
        val base = kotlinJob()
        val metadataOnly = kotlinJob {
            publicUrl("https://www.getonbrd.com/jobs/renamed-url")
            tags("kotlin" to "Kotlin", "kafka" to "Kafka")
            minSalary(6500)
            maxSalary(8500)
            remote(false)
            publishedAt(Instant.parse("2026-12-16T00:00:00Z"))
        }
        val textChanged = kotlinJob {
            description("Requirements", "<p>Lead distributed Kotlin &amp; Kafka settlement.</p>")
        }
        val titleChanged = kotlinJob { title(PostingExamples.TITLE_UPDATED) }
        server.willReturnPage(
            jobs = listOf(base, metadataOnly, textChanged, titleChanged),
            page = 1,
            totalPages = 1,
        )

        val postings = client().use { it.fetchPage("programming", page = 1) }.postings

        assertEquals(postings[0].contentHash, postings[1].contentHash)
        assertNotEquals(postings[0].contentHash, postings[2].contentHash)
        assertNotEquals(postings[0].contentHash, postings[3].contentHash)
    }

    @ParameterizedTest(name = "{0} throws a retryable {1}")
    @MethodSource("transientFailures")
    fun `transient failures are classified as retryable without exposing the provider body`(
        stageFailure: (FakeGetOnBoardServer) -> Unit,
        expectedErrorType: Class<out UpstreamError>,
    ) {
        stageFailure(server)

        val error =
            assertThrows<UpstreamError> { client().use { it.fetchPage("programming", page = 1) } }

        assertEquals(expectedErrorType, error.javaClass)
        assertTrue(error.isRetryable)
        assertFalse(error.clientMessage.contains(INTERNAL_BODY_SECRET))
    }

    @ParameterizedTest(name = "{0} throws a non-retryable UpstreamError")
    @MethodSource("permanentFailures")
    fun `permanent failures are classified as non-retryable without exposing the provider body`(
        stageFailure: (FakeGetOnBoardServer) -> Unit,
    ) {
        stageFailure(server)

        val error =
            assertThrows<UpstreamError> { client().use { it.fetchPage("programming", page = 1) } }

        assertEquals(UpstreamError::class.java, error.javaClass)
        assertFalse(error.isRetryable)
        assertFalse(error.clientMessage.contains(INTERNAL_BODY_SECRET))
    }

    @Test
    fun `a server that never answers surfaces as a retryable timeout`() {
        server.willTimeOut(delay = Duration.ofMinutes(1))

        val error =
            assertThrows<UpstreamTimeoutError> {
                client(requestTimeout = Duration.ofMillis(50)).use {
                    it.fetchPage("programming", page = 1)
                }
            }

        assertTrue(error.isRetryable)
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

    private fun client(
        perPage: Int = GetOnBoardClient.DEFAULT_PER_PAGE,
        requestTimeout: Duration = GetOnBoardClient.DEFAULT_REQUEST_TIMEOUT,
    ) =
        GetOnBoardClient(
            baseUrl = server.baseUrl,
            perPage = perPage,
            requestTimeout = requestTimeout,
        )

    private fun kotlinJob(changes: GetOnBoardJobBuilder.() -> Unit = {}) = getOnBoardJob {
        title(PostingExamples.TITLE_KOTLIN)
        company(PostingExamples.COMPANY_ACME)
        changes()
    }

    private val server = FakeGetOnBoardServer()

    companion object {
        private const val INTERNAL_BODY_SECRET = "internal-upstream-stacktrace-token"

        @JvmStatic
        fun transientFailures() =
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
                    Named.of("dropped connection") { s: FakeGetOnBoardServer ->
                        s.willDropConnection()
                    },
                    UpstreamError::class.java,
                ),
            )

        @JvmStatic
        fun permanentFailures() =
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
