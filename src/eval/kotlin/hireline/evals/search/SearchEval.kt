package hireline.evals.search

import hireline.core.postings.app.postings.GetPostings
import hireline.core.postings.app.postings.SearchPostings
import hireline.core.postings.app.postings.models.PostingMatchDto
import hireline.core.postings.app.postings.models.PostingSummaryDto
import hireline.platform.bus.QueryHandler

class SearchEval(
    private val storedPostings: QueryHandler<GetPostings, List<PostingSummaryDto>>,
    private val search: QueryHandler<SearchPostings, List<PostingMatchDto>>,
    private val searchWithoutLimits: QueryHandler<SearchPostings, List<PostingMatchDto>>,
    private val maxPostings: Int,
) {
    fun run(questions: List<SearchQuestion>): SearchScore {
        val externalIds = storedPostings.handle(GetPostings).associate { it.id to it.externalId }
        requireStored(questions, externalIds.values.toSet())
        return SearchScore(questions.map { score(it, externalIds) }, maxPostings)
    }

    private fun requireStored(questions: List<SearchQuestion>, stored: Set<String>) {
        val stale =
            questions
                .associate { it.question to it.labelsMissingFrom(stored) }
                .filterValues { it.isNotEmpty() }
        if (stale.isNotEmpty()) throw StaleLabelsError(stale)
    }

    private fun score(labels: SearchQuestion, externalIds: Map<String, String>): QuestionScore {
        val query = SearchPostings(labels.question)
        return QuestionScore(
            labels = labels,
            returned = ranked(search.handle(query), externalIds),
            everyPosting = ranked(searchWithoutLimits.handle(query), externalIds),
        )
    }

    private fun ranked(matches: List<PostingMatchDto>, externalIds: Map<String, String>) =
        matches.mapIndexed { index, match ->
            RankedPosting(
                externalId = externalIds.getValue(match.postingId),
                title = match.title,
                rank = index + 1,
                distance = match.distance,
            )
        }
}
