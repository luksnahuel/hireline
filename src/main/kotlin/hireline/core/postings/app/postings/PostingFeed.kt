package hireline.core.postings.app.postings

interface PostingFeed {
    fun fetch(category: String, maxPages: Int): List<FeedPosting>
}
