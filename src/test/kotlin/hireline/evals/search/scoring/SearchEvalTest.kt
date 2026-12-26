package hireline.evals.search.scoring

import hireline.core.postings.app.postings.SearchPostings
import hireline.core.postings.app.postings.models.PostingMatchDto
import hireline.core.postings.app.postings.models.PostingSummaryDto
import hireline.evals.search.questions.LabeledQuestion
import hireline.evals.search.questions.StaleLabelsError
import hireline.platform.bus.QueryHandler
import hireline.testsupport.evals.search.SearchEvalExamples.AGENTS
import hireline.testsupport.evals.search.SearchEvalExamples.KOTLIN
import hireline.testsupport.evals.search.SearchEvalExamples.QUESTION
import hireline.testsupport.evals.search.SearchEvalExamples.TECH_LEAD
import hireline.testsupport.evals.search.SearchEvalExamples.question
import hireline.testsupport.evals.search.SearchEvalExamples.ranked
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class SearchEvalTest {
    @Test
    fun `ranks postings by external id and finds the cut ones in the search without limits`() {
        val eval =
            eval(
                stored = listOf(KOTLIN, AGENTS, TECH_LEAD),
                returned = listOf(match(KOTLIN, 0.31)),
                withoutLimits = listOf(match(KOTLIN, 0.31), match(AGENTS, 0.53)),
            )

        val score = eval.run(listOf(question())).questions.single()

        assertEquals(listOf(ranked(KOTLIN, 1, 0.31, title = titleOf(KOTLIN))), score.returned)
        assertEquals(
            mapOf(AGENTS to ranked(AGENTS, 2, 0.53, title = titleOf(AGENTS))),
            score.expectedMissing,
        )
    }

    @Test
    fun `scores each question with the results of its own search`() {
        val aiQuestion = "backend engineer remote AI"
        val eval =
            SearchEval(
                storedPostings = { listOf(KOTLIN, AGENTS, TECH_LEAD).map(::summary) },
                search =
                    resultsByQuestion(
                        QUESTION to listOf(match(KOTLIN, 0.31)),
                        aiQuestion to listOf(match(AGENTS, 0.42)),
                    ),
                searchWithoutLimits =
                    resultsByQuestion(
                        QUESTION to listOf(match(KOTLIN, 0.31), match(TECH_LEAD, 0.53)),
                        aiQuestion to listOf(match(AGENTS, 0.42), match(KOTLIN, 0.61)),
                    ),
                maxPostings = 5,
            )

        val score =
            eval.run(
                listOf(
                    question(QUESTION, expected = listOf(KOTLIN, TECH_LEAD), unwanted = listOf()),
                    question(aiQuestion, expected = listOf(AGENTS, KOTLIN), unwanted = listOf()),
                ),
            )

        val (kotlinScore, aiScore) = score.questions
        assertEquals(listOf(KOTLIN), kotlinScore.returned.map { it.externalId })
        assertEquals(0.53, kotlinScore.expectedMissing.getValue(TECH_LEAD)?.distance)
        assertEquals(listOf(AGENTS), aiScore.returned.map { it.externalId })
        assertEquals(0.61, aiScore.expectedMissing.getValue(KOTLIN)?.distance)
    }

    @Test
    fun `caps the best possible total at the postings its search returns at most`() {
        val eval =
            eval(
                stored = listOf(KOTLIN, AGENTS, TECH_LEAD),
                returned = listOf(match(KOTLIN, 0.31)),
                withoutLimits = listOf(match(KOTLIN, 0.31)),
                maxPostings = 2,
            )
        val threeExpected =
            question(expected = listOf(KOTLIN, AGENTS, TECH_LEAD), unwanted = listOf())

        val score = eval.run(listOf(threeExpected))

        assertEquals(2, score.maxPostings)
        assertEquals(2, score.bestPossibleFound)
    }

    @Test
    fun `names a stale label once when its question repeats it`() {
        val eval = eval(stored = listOf(KOTLIN), returned = listOf(), withoutLimits = listOf())
        val stale = question(expected = listOf(KOTLIN, AGENTS), unwanted = listOf())

        val error = assertThrows(StaleLabelsError::class.java) { eval.run(listOf(stale, stale)) }

        assertEquals(mapOf(QUESTION to listOf(AGENTS)), error.labelsByQuestion)
    }

    @Test
    fun `names the stale label of a question that is in the file twice`() {
        val eval = eval(stored = listOf(KOTLIN), returned = listOf(), withoutLimits = listOf())
        val stale = question(expected = listOf(KOTLIN, AGENTS), unwanted = listOf())
        val sameQuestionUpToDate = question(expected = listOf(KOTLIN), unwanted = listOf())

        val error =
            assertThrows(StaleLabelsError::class.java) {
                eval.run(listOf(stale, sameQuestionUpToDate))
            }

        assertEquals(mapOf(QUESTION to listOf(AGENTS)), error.labelsByQuestion)
    }

    @ParameterizedTest
    @MethodSource("staleLabels")
    fun `stops before searching and names a label whose posting is not stored`(
        labeledQuestion: LabeledQuestion,
    ) {
        val eval =
            SearchEval(
                storedPostings = { listOf(summary(KOTLIN)) },
                search = { error("searched with stale labels") },
                searchWithoutLimits = { error("searched with stale labels") },
                maxPostings = 5,
            )

        val error = assertThrows(StaleLabelsError::class.java) { eval.run(listOf(labeledQuestion)) }

        assertEquals(mapOf(QUESTION to listOf(AGENTS)), error.labelsByQuestion)
        assertEquals(
            "Stale labels, no stored posting has these external ids:\n  $QUESTION: $AGENTS",
            error.message,
        )
    }

    private fun eval(
        stored: List<String>,
        returned: List<PostingMatchDto>,
        withoutLimits: List<PostingMatchDto>,
        maxPostings: Int = 5,
    ) =
        SearchEval(
            storedPostings = { stored.map(::summary) },
            search = { returned },
            searchWithoutLimits = { withoutLimits },
            maxPostings = maxPostings,
        )

    private fun resultsByQuestion(vararg results: Pair<String, List<PostingMatchDto>>) =
        QueryHandler<SearchPostings, List<PostingMatchDto>> { query ->
            results.toMap().getValue(query.question)
        }

    private fun summary(externalId: String) =
        PostingSummaryDto(
            id = idOf(externalId),
            source = "getonboard",
            externalId = externalId,
            title = titleOf(externalId),
            company = "Acme",
            publicUrl = "https://www.getonbrd.com/jobs/$externalId",
            remote = true,
            remoteModality = "fully_remote",
            countries = listOf("AR"),
            lang = "en",
            seniority = "senior",
            modality = "full_time",
            tags = emptyList(),
            minSalary = null,
            maxSalary = null,
            publishedAt = null,
            ingestedAt = "2026-12-01T00:00:00Z",
            updatedAt = "2026-12-01T00:00:00Z",
            chunkCount = 1,
        )

    private fun match(externalId: String, distance: Double) =
        PostingMatchDto(
            postingId = idOf(externalId),
            title = titleOf(externalId),
            company = "Acme",
            publicUrl = "https://www.getonbrd.com/jobs/$externalId",
            remote = true,
            remoteModality = "fully_remote",
            countries = listOf("AR"),
            seniority = "senior",
            minSalary = null,
            maxSalary = null,
            excerpt = "We build services in Kotlin.",
            distance = distance,
        )

    private fun idOf(externalId: String) = "id-of-$externalId"

    private fun titleOf(externalId: String) = "Title of $externalId"

    companion object {
        @JvmStatic
        fun staleLabels() =
            listOf(
                Named.of(
                    "expected",
                    question(expected = listOf(KOTLIN, AGENTS), unwanted = listOf()),
                ),
                Named.of(
                    "unwanted",
                    question(expected = listOf(KOTLIN), unwanted = listOf(AGENTS)),
                ),
            )
    }
}
