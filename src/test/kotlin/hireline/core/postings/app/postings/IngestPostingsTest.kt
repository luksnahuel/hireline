package hireline.core.postings.app.postings

import hireline.core.postings.app.postings.models.IngestPostingsResultDto
import hireline.core.postings.domain.postings.InvalidPostingError
import hireline.core.postings.domain.postings.PostingChunker
import hireline.core.postings.domain.postings.PostingSection
import hireline.platform.embeddings.EmbeddingsProviderError
import hireline.platform.embeddings.EmbeddingsRateLimitedError
import hireline.platform.embeddings.EmbeddingsTimeoutError
import hireline.platform.errors.UpstreamError
import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.errors.UpstreamTimeoutError
import hireline.platform.time.Clock
import hireline.testsupport.core.postings.postings.FakePostingFeed
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.fixtures.MemoryRepositoryProvider
import hireline.testsupport.platform.embeddings.FakeEmbeddings
import hireline.testsupport.testing.LogCapture
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.slf4j.event.Level

class IngestPostingsTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCommands")
    fun `rejects invalid category or maxPages without calling feed or embeddings`(
        command: IngestPostings,
    ) {
        assertThrows<InvalidPostingError> { handler().handle(command) }

        assertEquals(emptyList<FakePostingFeed.FetchRequest>(), feed.recordedRequests)
        assertEquals(emptyList<List<String>>(), embeddings.batches)
        assertEquals(emptyList<Any>(), repositories.postings.all())
    }

    @Test
    fun `ingests new postings, embeds chunks, and stores postings with ordered chunks`() {
        val kotlinJob = feedPosting()
        val platformJob =
            feedPosting(
                externalId = PostingExamples.EXTERNAL_ID_PLATFORM,
                title = PostingExamples.TITLE_PLATFORM,
                company = PostingExamples.COMPANY_HORIZON,
                publicUrl = PostingExamples.URL_PLATFORM,
                sections =
                    listOf(
                        PostingSection("About", PostingExamples.DESCRIPTION_PLATFORM),
                    ),
                contentHash = PostingExamples.HASH_V2,
            )
        feed.willReturn(listOf(kotlinJob, platformJob))
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)

        val result = handler().handle(IngestPostings(category = "programming", maxPages = 2))

        assertEquals(
            IngestPostingsResultDto(
                fetched = 2,
                created = 2,
                updated = 0,
                unchanged = 0,
                failed = 0,
            ),
            result,
        )
        val savedKotlin =
            requireNotNull(
                repositories.postings.findByExternalId(
                    PostingExamples.SOURCE_GETONBOARD,
                    PostingExamples.EXTERNAL_ID_KOTLIN,
                ),
            )
        val savedPlatform =
            requireNotNull(
                repositories.postings.findByExternalId(
                    PostingExamples.SOURCE_GETONBOARD,
                    PostingExamples.EXTERNAL_ID_PLATFORM,
                ),
            )
        assertEquals(PostingExamples.TITLE_KOTLIN, savedKotlin.details.title)
        assertEquals(PostingExamples.INGESTED_AT, savedKotlin.ingestedAt)
        assertEquals(PostingExamples.INGESTED_AT, savedKotlin.updatedAt)
        val kotlinChunks = repositories.postings.chunksOf(savedKotlin.id)
        assertEquals(1, kotlinChunks.size)
        assertEquals(0, kotlinChunks.single().chunkIndex)
        assertEquals(PostingExamples.EMBEDDING_MODEL, kotlinChunks.single().embeddingModel)
        assertEquals(1, repositories.postings.chunksOf(savedPlatform.id).size)
    }

    @Test
    fun `re-running ingestion with identical details sends no embedding request and preserves updatedAt`() {
        val job = feedPosting()
        feed.willReturn(listOf(job))
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)
        handler().handle(IngestPostings("programming", maxPages = 1))
        val initial =
            requireNotNull(
                repositories.postings.findByExternalId(job.source, job.externalId),
            )
        val initialChunks = repositories.postings.chunksOf(initial.id)
        embeddings.reset()
        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        feed.willReturn(listOf(job))

        val result = handler().handle(IngestPostings("programming", maxPages = 1))

        assertEquals(
            IngestPostingsResultDto(
                fetched = 1,
                created = 0,
                updated = 0,
                unchanged = 1,
                failed = 0,
            ),
            result,
        )
        assertEquals(emptyList<List<String>>(), embeddings.batches)
        val reloaded =
            requireNotNull(repositories.postings.findByExternalId(job.source, job.externalId))
        assertEquals(PostingExamples.INGESTED_AT, reloaded.updatedAt)
        assertEquals(initial.snapshot(), reloaded.snapshot())
        assertEquals(initialChunks, repositories.postings.chunksOf(initial.id))
    }

    @Test
    fun `metadata-only update saves posting without re-embedding and keeps existing chunks intact`() {
        val initialJob = feedPosting(tags = listOf("kotlin"), minSalary = 5500)
        feed.willReturn(listOf(initialJob))
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)
        handler().handle(IngestPostings("programming", maxPages = 1))
        val initial =
            requireNotNull(
                repositories.postings.findByExternalId(initialJob.source, initialJob.externalId),
            )
        val initialChunks = repositories.postings.chunksOf(initial.id)
        embeddings.reset()
        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        val metadataChanged =
            initialJob.copy(
                tags = listOf("kotlin", "postgresql", "fintech"),
                minSalary = 6500,
                maxSalary = 8500,
            )
        feed.willReturn(listOf(metadataChanged))

        val result = handler().handle(IngestPostings("programming", maxPages = 1))

        assertEquals(
            IngestPostingsResultDto(
                fetched = 1,
                created = 0,
                updated = 1,
                unchanged = 0,
                failed = 0,
            ),
            result,
        )
        assertEquals(emptyList<List<String>>(), embeddings.batches)
        val reloaded =
            requireNotNull(
                repositories.postings.findByExternalId(initialJob.source, initialJob.externalId),
            )
        assertEquals(initial.id, reloaded.id)
        assertEquals(PostingExamples.INGESTED_AT, reloaded.ingestedAt)
        assertEquals(PostingExamples.UPDATED_AT, reloaded.updatedAt)
        assertEquals(listOf("kotlin", "postgresql", "fintech"), reloaded.details.tags)
        assertEquals(6500, reloaded.details.minSalary)
        assertEquals(8500, reloaded.details.maxSalary)
        assertEquals(initialChunks, repositories.postings.chunksOf(initial.id))
    }

    @Test
    fun `content-changed update re-embeds text and replaces prior chunks atomically`() {
        val initialJob = feedPosting()
        feed.willReturn(listOf(initialJob))
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)
        handler().handle(IngestPostings("programming", maxPages = 1))
        val initial =
            requireNotNull(
                repositories.postings.findByExternalId(initialJob.source, initialJob.externalId),
            )
        val initialChunks = repositories.postings.chunksOf(initial.id)
        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        val updatedJob =
            initialJob.copy(
                title = PostingExamples.TITLE_UPDATED,
                sections = listOf(PostingSection("About", PostingExamples.DESCRIPTION_UPDATED)),
                contentHash = PostingExamples.HASH_V2,
            )
        feed.willReturn(listOf(updatedJob))
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)

        val result = handler().handle(IngestPostings("programming", maxPages = 1))

        assertEquals(
            IngestPostingsResultDto(
                fetched = 1,
                created = 0,
                updated = 1,
                unchanged = 0,
                failed = 0,
            ),
            result,
        )
        val reloaded =
            requireNotNull(
                repositories.postings.findByExternalId(initialJob.source, initialJob.externalId),
            )
        assertEquals(initial.id, reloaded.id)
        assertEquals(PostingExamples.TITLE_UPDATED, reloaded.details.title)
        assertEquals(PostingExamples.HASH_V2, reloaded.details.contentHash)
        assertEquals(PostingExamples.UPDATED_AT, reloaded.updatedAt)
        val replacedChunks = repositories.postings.chunksOf(initial.id)
        assertEquals(1, replacedChunks.size)
        assertNotEquals(initialChunks.single().id, replacedChunks.single().id)
        assertTrue(replacedChunks.single().content.contains(PostingExamples.DESCRIPTION_UPDATED))
    }

    @Test
    fun `deduplicates repeated source and externalId across pages before embedding`() {
        val original = feedPosting(externalId = PostingExamples.EXTERNAL_ID_KOTLIN)
        val duplicateAcrossPages =
            original.copy(
                title = PostingExamples.TITLE_UPDATED,
                contentHash = PostingExamples.HASH_V2,
            )
        feed.willReturn(listOf(original, duplicateAcrossPages))
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)

        val result = handler().handle(IngestPostings("programming", maxPages = 2))

        assertEquals(
            IngestPostingsResultDto(
                fetched = 1,
                created = 1,
                updated = 0,
                unchanged = 0,
                failed = 0,
            ),
            result,
        )
        assertEquals(1, repositories.postings.all().size)
        assertEquals(
            PostingExamples.TITLE_KOTLIN,
            repositories.postings
                .findByExternalId(original.source, original.externalId)
                ?.details
                ?.title,
        )
    }

    @ParameterizedTest(name = "isolates malformed posting with {0}")
    @MethodSource("malformedPostings")
    fun `logs warning with externalId, counts malformed posting as failed, and continues batch`(
        malformed: FeedPosting,
    ) {
        val valid =
            feedPosting(
                externalId = PostingExamples.EXTERNAL_ID_PLATFORM,
                title = PostingExamples.TITLE_PLATFORM,
                company = PostingExamples.COMPANY_HORIZON,
                publicUrl = PostingExamples.URL_PLATFORM,
            )
        feed.willReturn(listOf(malformed, valid))
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)

        val (result, logs) =
            LogCapture.capture(IngestPostings.Handler::class) {
                handler().handle(IngestPostings("programming", maxPages = 1))
            }

        assertEquals(
            IngestPostingsResultDto(
                fetched = 2,
                created = 1,
                updated = 0,
                unchanged = 0,
                failed = 1,
            ),
            result,
        )
        val warning = logs.single()
        assertEquals(Level.WARN, warning.level)
        assertTrue(warning.message.contains(malformed.externalId))
        assertEquals(1, repositories.postings.all().size)
        assertEquals(
            PostingExamples.EXTERNAL_ID_PLATFORM,
            repositories.postings.all().single().externalId,
        )
    }

    @ParameterizedTest(name = "isolates transient embedding {0} on new posting")
    @MethodSource("transientEmbeddingErrors")
    fun `transient embedding error on a new posting logs warning, skips writing it, and continues batch`(
        transientError: UpstreamError,
    ) {
        val failingJob = feedPosting(externalId = PostingExamples.EXTERNAL_ID_KOTLIN)
        val healthyJob =
            feedPosting(
                externalId = PostingExamples.EXTERNAL_ID_PLATFORM,
                title = PostingExamples.TITLE_PLATFORM,
                company = PostingExamples.COMPANY_HORIZON,
                publicUrl = PostingExamples.URL_PLATFORM,
            )
        feed.willReturn(listOf(failingJob, healthyJob))
        embeddings.willFail(transientError)
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)

        val (result, logs) =
            LogCapture.capture(IngestPostings.Handler::class) {
                handler().handle(IngestPostings("programming", maxPages = 1))
            }

        assertEquals(
            IngestPostingsResultDto(
                fetched = 2,
                created = 1,
                updated = 0,
                unchanged = 0,
                failed = 1,
            ),
            result,
        )
        val warning = logs.single()
        assertEquals(Level.WARN, warning.level)
        assertTrue(warning.message.contains(PostingExamples.EXTERNAL_ID_KOTLIN))
        assertNull(
            repositories.postings.findByExternalId(
                PostingExamples.SOURCE_GETONBOARD,
                PostingExamples.EXTERNAL_ID_KOTLIN,
            ),
        )
        assertEquals(
            PostingExamples.TITLE_PLATFORM,
            repositories.postings
                .findByExternalId(
                    PostingExamples.SOURCE_GETONBOARD,
                    PostingExamples.EXTERNAL_ID_PLATFORM,
                )
                ?.details
                ?.title,
        )
    }

    @Test
    fun `transient embedding error on a content-changed posting preserves existing posting and old chunks`() {
        val originalJob = feedPosting()
        feed.willReturn(listOf(originalJob))
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)
        handler().handle(IngestPostings("programming", maxPages = 1))
        val storedBefore =
            requireNotNull(
                repositories.postings.findByExternalId(originalJob.source, originalJob.externalId),
            )
        val chunksBefore = repositories.postings.chunksOf(storedBefore.id)

        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        val editedJob =
            originalJob.copy(
                title = PostingExamples.TITLE_UPDATED,
                sections = listOf(PostingSection("About", PostingExamples.DESCRIPTION_UPDATED)),
                contentHash = PostingExamples.HASH_V2,
            )
        feed.willReturn(listOf(editedJob))
        embeddings.willFail(EmbeddingsTimeoutError())

        val (result, logs) =
            LogCapture.capture(IngestPostings.Handler::class) {
                handler().handle(IngestPostings("programming", maxPages = 1))
            }

        assertEquals(
            IngestPostingsResultDto(
                fetched = 1,
                created = 0,
                updated = 0,
                unchanged = 0,
                failed = 1,
            ),
            result,
        )
        val warning = logs.single()
        assertEquals(Level.WARN, warning.level)
        assertTrue(warning.message.contains(originalJob.externalId))
        val storedAfter =
            requireNotNull(
                repositories.postings.findByExternalId(originalJob.source, originalJob.externalId),
            )
        assertEquals(storedBefore.snapshot(), storedAfter.snapshot())
        assertEquals(chunksBefore, repositories.postings.chunksOf(storedBefore.id))
    }

    @ParameterizedTest(name = "fails fast on permanent embedding {0}")
    @MethodSource("permanentEmbeddingErrors")
    fun `permanent embedding error aborts the batch immediately without embedding remaining postings`(
        permanentError: UpstreamError,
    ) {
        val firstJob = feedPosting(externalId = PostingExamples.EXTERNAL_ID_KOTLIN)
        val secondJob =
            feedPosting(
                externalId = PostingExamples.EXTERNAL_ID_PLATFORM,
                title = PostingExamples.TITLE_PLATFORM,
            )
        feed.willReturn(listOf(firstJob, secondJob))
        embeddings.willFail(permanentError)
        embeddings.willReturnForEachInput(model = PostingExamples.EMBEDDING_MODEL)

        val thrown =
            assertThrows<UpstreamError> {
                handler().handle(IngestPostings("programming", maxPages = 1))
            }

        assertEquals(permanentError, thrown)
        assertEquals(emptyList<Any>(), repositories.postings.all())
    }

    @ParameterizedTest(name = "propagates feed {0}")
    @MethodSource("feedUpstreamErrors")
    fun `feed upstream failure propagates immediately leaving storage untouched`(
        feedError: UpstreamError,
    ) {
        feed.willFail(feedError)

        val thrown =
            assertThrows<UpstreamError> {
                handler().handle(IngestPostings("programming", maxPages = 1))
            }

        assertEquals(feedError, thrown)
        assertEquals(emptyList<List<String>>(), embeddings.batches)
        assertEquals(emptyList<Any>(), repositories.postings.all())
    }

    @BeforeEach
    fun setUp() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        repositories = MemoryRepositoryProvider()
        feed = FakePostingFeed()
        embeddings = FakeEmbeddings()
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    private fun handler() =
        IngestPostings.Handler(
            feed = feed,
            postings = repositories.postings,
            chunker = PostingChunker(),
            embeddings = embeddings,
        )

    private lateinit var repositories: MemoryRepositoryProvider
    private lateinit var feed: FakePostingFeed
    private lateinit var embeddings: FakeEmbeddings

    companion object {
        private fun feedPosting(
            source: String = PostingExamples.SOURCE_GETONBOARD,
            externalId: String = PostingExamples.EXTERNAL_ID_KOTLIN,
            title: String = PostingExamples.TITLE_KOTLIN,
            company: String = PostingExamples.COMPANY_ACME,
            publicUrl: String = PostingExamples.URL_KOTLIN,
            sections: List<PostingSection> =
                listOf(PostingSection("About", PostingExamples.DESCRIPTION_KOTLIN)),
            tags: List<String> = listOf("kotlin", "postgresql"),
            minSalary: Int? = 5500,
            maxSalary: Int? = 7500,
            contentHash: String = PostingExamples.HASH_V1,
        ) =
            FeedPosting(
                source = source,
                externalId = externalId,
                title = title,
                company = company,
                publicUrl = publicUrl,
                sections = sections,
                remote = true,
                remoteModality = "fully_remote",
                countries = listOf("AR", "CL"),
                lang = "en",
                seniority = "senior",
                modality = "full_time",
                tags = tags,
                minSalary = minSalary,
                maxSalary = maxSalary,
                publishedAt = PostingExamples.PUBLISHED_AT,
                contentHash = contentHash,
            )

        @JvmStatic
        fun invalidCommands() =
            listOf(
                Named.of("blank category", IngestPostings(category = "   ", maxPages = 1)),
                Named.of("zero maxPages", IngestPostings(category = "programming", maxPages = 0)),
                Named.of(
                    "negative maxPages",
                    IngestPostings(category = "programming", maxPages = -3),
                ),
            )

        @JvmStatic
        fun malformedPostings() =
            listOf(
                Named.of("blank source", feedPosting(source = "   ", externalId = "bad-source-5")),
                Named.of("blank externalId", feedPosting(externalId = "   ")),
                Named.of("blank title", feedPosting(externalId = "bad-title-1", title = " ")),
                Named.of("blank company", feedPosting(externalId = "bad-company-2", company = "")),
                Named.of("blank publicUrl", feedPosting(externalId = "bad-url-3", publicUrl = "")),
                Named.of(
                    "all sections blank",
                    feedPosting(
                        externalId = "bad-desc-4",
                        sections = listOf(PostingSection("About", "   ")),
                    ),
                ),
            )

        @JvmStatic
        fun transientEmbeddingErrors() =
            listOf(
                Named.of("429 rate limit", EmbeddingsRateLimitedError()),
                Named.of("503 server error", EmbeddingsProviderError.answered(503, "unavailable")),
                Named.of("timeout", EmbeddingsTimeoutError()),
            )

        @JvmStatic
        fun permanentEmbeddingErrors() =
            listOf(
                Named.of("401 unauthorized", EmbeddingsProviderError.answered(401, "invalid key")),
                Named.of("400 bad request", EmbeddingsProviderError.answered(400, "bad input")),
                Named.of(
                    "dimension mismatch",
                    EmbeddingsProviderError.unusableAnswer("expected 1024 dimensions, got 768"),
                ),
            )

        @JvmStatic
        fun feedUpstreamErrors() =
            listOf(
                Named.of(
                    "503 provider error",
                    UpstreamError("Get on Board failed", isRetryable = true),
                ),
                Named.of("429 rate limit", UpstreamRateLimitedError("Get on Board rate limited")),
                Named.of("timeout", UpstreamTimeoutError("Get on Board timed out")),
            )
    }
}
