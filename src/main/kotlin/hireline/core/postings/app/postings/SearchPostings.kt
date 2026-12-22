package hireline.core.postings.app.postings

import hireline.core.postings.app.postings.models.PostingMatchDto
import hireline.platform.bus.Query

data class SearchPostings(val question: String) : Query<List<PostingMatchDto>> {
    override fun toString() = "SearchPostings(questionLength=${question.length})"
}
