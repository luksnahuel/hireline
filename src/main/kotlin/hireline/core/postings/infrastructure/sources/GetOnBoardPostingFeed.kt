package hireline.core.postings.infrastructure.sources

import hireline.core.postings.app.postings.FeedPosting
import hireline.core.postings.app.postings.PostingFeed
import hireline.platform.upstream.RetryPolicy
import java.time.Duration

internal class GetOnBoardPostingFeed(
    private val fetchPage: (category: String, page: Int) -> GetOnBoardPage,
    retryDelays: List<Duration> = DEFAULT_RETRY_DELAYS,
) : PostingFeed {
    private val retryPolicy = RetryPolicy(retryDelays)

    override fun fetch(category: String, maxPages: Int): List<FeedPosting> {
        val collected = mutableListOf<FeedPosting>()
        for (page in 1..maxPages) {
            val result = retryPolicy.execute { fetchPage(category, page) }
            if (result.postings.isEmpty()) break
            collected += result.postings
            if (page >= result.totalPages) break
        }
        return collected
    }

    companion object {
        val DEFAULT_RETRY_DELAYS: List<Duration> =
            listOf(Duration.ofMillis(500), Duration.ofSeconds(2))
    }
}
