package hireline.testsupport.core.postings.postings

import hireline.core.postings.app.postings.FeedPosting
import hireline.core.postings.app.postings.PostingFeed
import hireline.platform.errors.UpstreamError

class FakePostingFeed : PostingFeed {
    private val responses = ArrayDeque<(String, Int) -> List<FeedPosting>>()
    private val requests = mutableListOf<FetchRequest>()

    val recordedRequests: List<FetchRequest>
        get() = requests.toList()

    fun willReturn(postings: List<FeedPosting>) {
        responses.addLast { _, _ -> postings }
    }

    fun willFail(error: UpstreamError) {
        responses.addLast { _, _ -> throw error }
    }

    fun reset() {
        responses.clear()
        requests.clear()
    }

    override fun fetch(category: String, maxPages: Int): List<FeedPosting> {
        requests += FetchRequest(category, maxPages)
        val next =
            responses.removeFirstOrNull()
                ?: throw IllegalStateException("No response staged in FakePostingFeed")
        return next(category, maxPages)
    }

    data class FetchRequest(val category: String, val maxPages: Int)
}
