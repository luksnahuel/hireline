package hireline.core.postings.infrastructure.sources

import hireline.core.postings.app.postings.FeedPosting

internal data class GetOnBoardPage(val postings: List<FeedPosting>, val totalPages: Int)
