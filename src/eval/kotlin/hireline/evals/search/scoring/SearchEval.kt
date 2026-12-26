package hireline.evals.search.scoring

import hireline.core.postings.app.postings.GetPostings
import hireline.core.postings.app.postings.SearchPostings
import hireline.core.postings.app.postings.models.PostingMatchDto
import hireline.core.postings.app.postings.models.PostingSummaryDto
import hireline.evals.search.questions.LabeledQuestion
import hireline.evals.search.questions.StaleLabelsError
import hireline.platform.bus.QueryHandler

class SearchEval(
    private val storedPostings: QueryHandler<GetPostings, List<PostingSummaryDto>>,
    private val search: QueryHandler<SearchPostings, List<PostingMatchDto>>,
    private val searchWithoutLimits: QueryHandler<SearchPostings, List<PostingMatchDto>>,
    private val maxPostings: Int,
) {
    fun run(questions: List<LabeledQuestion>): SearchScore {
        val externalIds = storedPostings.handle(GetPostings).associate { it.id to it.externalId }
        requireStored(questions, externalIds.values.toSet())
        return SearchScore(questions.map { score(it, externalIds) }, maxPostings)
    }

    private fun requireStored(questions: List<LabeledQuestion>, stored: Set<String>) {
        val stale =
            questions
                .groupBy({ it.question }, { it.labelsMissingFrom(stored) })
                .mapValues { (_, missingLabels) -> missingLabels.flatten().distinct() }
                .filterValues { it.isNotEmpty() }
        if (stale.isNotEmpty()) throw StaleLabelsError(stale)
    }

    private fun score(
        labeledQuestion: LabeledQuestion,
        externalIds: Map<String, String>,
    ): QuestionScore {
        val query = SearchPostings(labeledQuestion.question)
        return QuestionScore(
            labeledQuestion = labeledQuestion,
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
