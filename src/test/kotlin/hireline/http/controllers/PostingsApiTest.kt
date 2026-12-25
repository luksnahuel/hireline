package hireline.http.controllers

import hireline.http.errors.ErrorResponder
import hireline.testsupport.core.postings.postings.FakeGetOnBoardServer
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.core.postings.postings.getOnBoardJob
import hireline.testsupport.core.postings.postings.posting
import hireline.testsupport.platform.embeddings.FakeEmbeddingsProvider
import hireline.testsupport.testing.ApiTest
import hireline.testsupport.testing.HirelineApi
import hireline.testsupport.testing.LogCapture
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.slf4j.event.Level

class PostingsApiTest : ApiTest() {
    @Test
    fun `POST postings ingest fetches from Get on Board, embeds chunks, and commits postings visible via GET`() {
        getOnBoardServer.willReturnPage(
            jobs =
                listOf(
                    getOnBoardJob {
                        id(PostingExamples.EXTERNAL_ID_KOTLIN)
                        title(PostingExamples.TITLE_KOTLIN)
                    },
                ),
            page = 1,
            perPage = 10,
            totalPages = 1,
        )
        embeddingsProvider.willReturn(listOf(PostingExamples.vector1024(1).toFloatList()))

        val result = api.ingestPostings(category = "programming", maxPages = 1)

        assertEquals(
            HirelineApi.IngestPostingsJson(
                fetched = 1,
                created = 1,
                updated = 0,
                unchanged = 0,
                failed = 0,
            ),
            result,
        )
        val listed = api.listPostings()
        assertEquals(1, listed.size)
        val summary = listed.single()
        assertEquals(PostingExamples.EXTERNAL_ID_KOTLIN, summary.externalId)
        assertEquals(PostingExamples.TITLE_KOTLIN, summary.title)
        assertEquals(1, summary.chunkCount)
        val detail = api.readPosting(summary.id)
        assertEquals(1, detail.chunks.size)
        assertEquals(PostingExamples.EMBEDDING_MODEL, detail.chunks.single().embeddingModel)
    }

    @Test
    fun `POST postings ingest with an empty body uses default category and maxPages`() {
        getOnBoardServer.willReturnPage(jobs = emptyList(), page = 1, perPage = 10, totalPages = 1)

        val result = api.ingestPostingsWithEmptyBody()

        assertEquals(
            HirelineApi.IngestPostingsJson(
                fetched = 0,
                created = 0,
                updated = 0,
                unchanged = 0,
                failed = 0,
            ),
            result,
        )
        assertEquals("programming", getOnBoardServer.recordedRequests.single().category)
    }

    @Test
    fun `GET postings returns seeded posting summaries with chunk counts`() {
        val saved = scenario.posting {
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_KOTLIN)
            company(PostingExamples.COMPANY_ACME)
            chunk { content(PostingExamples.CHUNK_ABOUT) }
            chunk { content(PostingExamples.CHUNK_REQUIREMENTS) }
        }

        val summaries = api.listPostings()

        assertEquals(1, summaries.size)
        assertEquals(saved.id.toString(), summaries.single().id)
        assertEquals(PostingExamples.TITLE_KOTLIN, summaries.single().title)
        assertEquals(2, summaries.single().chunkCount)
    }

    @Test
    fun `GET postings by id returns detail and chunks without exposing raw embedding vectors`() {
        val saved = scenario.posting {
            title(PostingExamples.TITLE_KOTLIN)
            description(PostingExamples.DESCRIPTION_KOTLIN)
            chunk { content(PostingExamples.CHUNK_ABOUT) }
        }

        val rawJson = api.readPostingRaw(saved.id.toString())
        val detail = api.readPosting(saved.id.toString())

        assertEquals(saved.id.toString(), detail.id)
        assertEquals(PostingExamples.DESCRIPTION_KOTLIN, detail.description)
        assertEquals(1, detail.chunks.size)
        assertEquals(PostingExamples.CHUNK_ABOUT, detail.chunks.single().content)
        assertFalse(rawJson.contains("\"embedding\""))
    }

    @Test
    fun `GET postings search returns the matching postings for the question`() {
        val saved = scenario.posting {
            title(PostingExamples.TITLE_KOTLIN)
            chunk {
                content(PostingExamples.CHUNK_ABOUT)
                embedding(PostingExamples.vector1024(1))
            }
        }
        embeddingsProvider.willReturn(listOf(PostingExamples.vector1024(1).toFloatList()))

        val matches = api.searchPostings("Which remote Kotlin roles are there?")

        val match = matches.single()
        assertEquals(saved.id.toString(), match.postingId)
        assertEquals(PostingExamples.TITLE_KOTLIN, match.title)
        assertEquals(PostingExamples.CHUNK_ABOUT, match.excerpt)
        assertEquals(0.0, match.distance, 1e-6)
    }

    @Test
    fun `GET postings search embeds the decoded question exactly as asked`() {
        val question = "  ¿Qué roles de Kotlin & C++ son 100% remotos?\n"
        embeddingsProvider.willReturn(listOf(PostingExamples.vector1024(1).toFloatList()))

        api.searchPostings(question)

        assertEquals(listOf(question), embeddingsProvider.lastRequest.input)
    }

    @Test
    fun `POST postings ingest with malformed JSON returns 400 InvalidBodyError`() {
        val error = api.ingestPostingsBodyExpectingError("{not json")

        assertEquals(400, error.status)
        assertEquals("InvalidBodyError", error.parsed.error)
    }

    @ParameterizedTest(name = "{0} returns 400 with {1}")
    @MethodSource("domainErrorRequests")
    fun `DomainError maps to 400 with its error class name`(
        request: (HirelineApi) -> HirelineApi.HttpError,
        expectedError: String,
    ) {
        val error = request(api)

        assertEquals(400, error.status)
        assertEquals(expectedError, error.parsed.error)
    }

    @Test
    fun `GET missing posting returns 404 with PostingNotFoundError`() {
        val error = api.readPostingExpectingError(UUID.randomUUID().toString())

        assertEquals(404, error.status)
        assertEquals("PostingNotFoundError", error.parsed.error)
    }

    @ParameterizedTest(name = "feed {0} maps to HTTP {1} with {2}")
    @MethodSource("feedUpstreamErrors")
    fun `feed upstream failures log diagnostics, return redacted gateway statuses, and leave database untouched`(
        stageFailure: (FakeGetOnBoardServer) -> Unit,
        expectedStatus: Int,
        expectedError: String,
    ) {
        repeat(3) { stageFailure(getOnBoardServer) }

        val (error, logs) =
            LogCapture.capture(ErrorResponder::class) {
                api.ingestPostingsExpectingError("programming", 1)
            }

        assertEquals(expectedStatus, error.status)
        assertEquals(expectedError, error.parsed.error)
        assertFalse(error.body.contains(INTERNAL_PROVIDER_DETAIL))
        val warning = logs.single()
        assertEquals(Level.WARN, warning.level)
        assertTrue(warning.message.contains("/postings/ingest"))
        assertEquals(emptyList<HirelineApi.PostingSummaryJson>(), api.listPostings())
    }

    @Test
    fun `permanent embeddings auth failure maps to redacted 502 EmbeddingsProviderError without leaking API key`() {
        getOnBoardServer.willReturnPage(
            jobs = listOf(getOnBoardJob()),
            page = 1,
            perPage = 10,
            totalPages = 1,
        )
        embeddingsProvider.willFailWith(
            401,
            """{"error":{"message":"Invalid key ${FakeEmbeddingsProvider.API_KEY} $INTERNAL_PROVIDER_DETAIL"}}""",
        )

        val (error, logs) =
            LogCapture.capture(ErrorResponder::class) {
                api.ingestPostingsExpectingError("programming", 1)
            }

        assertEquals(502, error.status)
        assertEquals("EmbeddingsProviderError", error.parsed.error)
        assertFalse(error.body.contains(FakeEmbeddingsProvider.API_KEY))
        assertFalse(error.body.contains(INTERNAL_PROVIDER_DETAIL))
        assertEquals(Level.WARN, logs.single().level)
        assertEquals(emptyList<HirelineApi.PostingSummaryJson>(), api.listPostings())
    }

    companion object {
        private const val INTERNAL_PROVIDER_DETAIL = "upstream-internal-trace-secret"

        @JvmStatic
        fun domainErrorRequests() =
            listOf(
                Arguments.of(
                    Named.of("Blank category") { api: HirelineApi ->
                        api.ingestPostingsExpectingError("   ", 1)
                    },
                    "InvalidPostingError",
                ),
                Arguments.of(
                    Named.of("Zero maxPages") { api: HirelineApi ->
                        api.ingestPostingsExpectingError("programming", 0)
                    },
                    "InvalidPostingError",
                ),
                Arguments.of(
                    Named.of("Malformed posting id") { api: HirelineApi ->
                        api.readPostingExpectingError("not-a-uuid")
                    },
                    "InvalidIdError",
                ),
                Arguments.of(
                    Named.of("Blank search question") { api: HirelineApi ->
                        api.searchPostingsExpectingError("   ")
                    },
                    "BlankSearchQuestionError",
                ),
                Arguments.of(
                    Named.of("Missing search question") { api: HirelineApi ->
                        api.searchPostingsExpectingError(null)
                    },
                    "BlankSearchQuestionError",
                ),
            )

        @JvmStatic
        fun feedUpstreamErrors() =
            listOf(
                Arguments.of(
                    Named.of("503 service unavailable") { server: FakeGetOnBoardServer ->
                        server.willFailWith(503, """{"error":"$INTERNAL_PROVIDER_DETAIL"}""")
                    },
                    502,
                    "UpstreamError",
                ),
                Arguments.of(
                    Named.of("429 rate limit") { server: FakeGetOnBoardServer ->
                        server.willFailWith(429, """{"error":"$INTERNAL_PROVIDER_DETAIL"}""")
                    },
                    503,
                    "UpstreamRateLimitedError",
                ),
                Arguments.of(
                    Named.of("timeout") { server: FakeGetOnBoardServer -> server.willTimeOut() },
                    504,
                    "UpstreamTimeoutError",
                ),
            )
    }
}
