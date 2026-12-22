package hireline.core.postings.infrastructure.sources

import hireline.core.postings.app.postings.FeedPosting
import hireline.core.postings.domain.postings.PostingSection
import hireline.platform.errors.UpstreamError
import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.errors.UpstreamTimeoutError
import hireline.testsupport.core.postings.postings.PostingExamples
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class GetOnBoardPostingFeedTest {
    @Test
    fun `collects every page in order and stops at the last page`() {
        pages.willReturn(page = 1, jobId = "job-page-1", totalPages = 2)
        pages.willReturn(page = 2, jobId = "job-page-2", totalPages = 2)

        val postings = feed().fetch(CATEGORY, maxPages = 5)

        assertEquals(listOf("job-page-1", "job-page-2"), postings.map { it.externalId })
    }

    @Test
    fun `stops paging at maxPages even when more pages remain`() {
        pages.willReturn(page = 1, jobId = "job-page-1", totalPages = 10)
        pages.willReturn(page = 2, jobId = "job-page-2", totalPages = 10)

        val postings = feed().fetch(CATEGORY, maxPages = 2)

        assertEquals(listOf("job-page-1", "job-page-2"), postings.map { it.externalId })
    }

    @Test
    fun `stops paging at the first empty page when the page count is unknown`() {
        pages.willReturn(page = 1, jobId = "job-page-1", totalPages = Int.MAX_VALUE)
        pages.willReturnNoJobs(page = 2, totalPages = Int.MAX_VALUE)

        val postings = feed().fetch(CATEGORY, maxPages = 5)

        assertEquals(listOf("job-page-1"), postings.map { it.externalId })
    }

    @ParameterizedTest(name = "{0} twice on the same page")
    @MethodSource("retryableErrors")
    fun `retries the page that failed without skipping or repeating postings`(
        error: UpstreamError,
    ) {
        pages.willReturn(page = 1, jobId = "job-page-1", totalPages = 3)
        repeat(2) { pages.willFail(page = 2, error) }
        pages.willReturn(page = 2, jobId = "job-page-2", totalPages = 3)
        pages.willReturn(page = 3, jobId = "job-page-3", totalPages = 3)

        val postings = feed().fetch(CATEGORY, maxPages = 5)

        assertEquals(
            listOf("job-page-1", "job-page-2", "job-page-3"),
            postings.map { it.externalId },
        )
    }

    @ParameterizedTest(name = "{0} three times on the same page")
    @MethodSource("retryableErrors")
    fun `a page that keeps failing surfaces its error instead of partial postings`(
        error: UpstreamError,
    ) {
        pages.willReturn(page = 1, jobId = "job-page-1", totalPages = 2)
        repeat(3) { pages.willFail(page = 2, error) }
        pages.willReturn(page = 2, jobId = "job-page-2", totalPages = 2)

        val thrown = assertThrows<UpstreamError> { feed().fetch(CATEGORY, maxPages = 5) }

        assertSame(error, thrown)
    }

    @Test
    fun `a permanent failure surfaces immediately without retrying the page`() {
        val permanent = UpstreamError("Get on Board failed", isRetryable = false)
        pages.willFail(page = 1, permanent)
        pages.willReturn(page = 1, jobId = "job-page-1", totalPages = 1)

        val thrown = assertThrows<UpstreamError> { feed().fetch(CATEGORY, maxPages = 1) }

        assertSame(permanent, thrown)
    }

    private fun feed() =
        GetOnBoardPostingFeed(
            fetchPage = pages::fetch,
            retryDelays = listOf(Duration.ZERO, Duration.ZERO),
        )

    private val pages = FakePages()

    private class FakePages {
        private val outcomes = mutableMapOf<Pair<String, Int>, ArrayDeque<() -> GetOnBoardPage>>()

        fun willReturn(page: Int, jobId: String, totalPages: Int) =
            stage(page) { GetOnBoardPage(listOf(posting(jobId)), totalPages) }

        fun willReturnNoJobs(page: Int, totalPages: Int) =
            stage(page) { GetOnBoardPage(emptyList(), totalPages) }

        fun willFail(page: Int, error: UpstreamError) = stage(page) { throw error }

        fun fetch(category: String, page: Int): GetOnBoardPage {
            val next =
                outcomes[category to page]?.removeFirstOrNull()
                    ?: throw IllegalStateException("No response staged for $category page $page")
            return next()
        }

        private fun stage(page: Int, outcome: () -> GetOnBoardPage) {
            outcomes.getOrPut(CATEGORY to page) { ArrayDeque() }.addLast(outcome)
        }

        private fun posting(externalId: String) =
            FeedPosting(
                source = PostingExamples.SOURCE_GETONBOARD,
                externalId = externalId,
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                publicUrl = PostingExamples.URL_KOTLIN,
                sections = listOf(PostingSection("About", PostingExamples.DESCRIPTION_KOTLIN)),
                remote = true,
                contentHash = PostingExamples.HASH_V1,
            )
    }

    companion object {
        private const val CATEGORY = "programming"

        @JvmStatic
        fun retryableErrors() =
            listOf(
                Named.of("timeout", UpstreamTimeoutError("Get on Board didn't answer in time")),
                Named.of("rate limit", UpstreamRateLimitedError("Get on Board is rate limited")),
                Named.of(
                    "service unavailable",
                    UpstreamError("Get on Board failed", isRetryable = true),
                ),
            )
    }
}
