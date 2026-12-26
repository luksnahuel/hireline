package hireline.evals.search.scoring

import hireline.testsupport.evals.search.SearchEvalExamples.KOTLIN
import hireline.testsupport.evals.search.SearchEvalExamples.TECH_LEAD
import hireline.testsupport.evals.search.SearchEvalExamples.nothingExpected
import hireline.testsupport.evals.search.SearchEvalExamples.question
import hireline.testsupport.evals.search.SearchEvalExamples.ranked
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SearchScoreTest {
    @Test
    fun `caps the best possible total at the postings a search can return`() {
        val expected = (1..6).map { "senior-software-engineer-$it" }
        val returned = expected.take(5).mapIndexed { index, id -> ranked(id, index + 1, 0.3) }
        val sixExpected = QuestionScore(question(expected = expected), returned, returned)

        val score = SearchScore(listOf(sixExpected), maxPostings = 5)

        assertEquals(5, score.expectedFound)
        assertEquals(6, score.expectedCount)
        assertEquals(5, score.bestPossibleFound)
    }

    @Test
    fun `adds up every question, capping the best possible total question by question`() {
        val sixExpected = (1..6).map { "senior-software-engineer-$it" }
        val fourFoundAndOneUnwanted =
            (sixExpected.take(4) + TECH_LEAD).mapIndexed { index, id -> ranked(id, index + 1, 0.3) }
        val oneFoundAndOneUnwanted = listOf(ranked(KOTLIN, 1, 0.31), ranked(TECH_LEAD, 2, 0.45))
        val questions =
            listOf(
                QuestionScore(
                    question(expected = sixExpected),
                    fourFoundAndOneUnwanted,
                    fourFoundAndOneUnwanted,
                ),
                QuestionScore(
                    question(unwanted = listOf(TECH_LEAD, "tech-lead-java-lima")),
                    oneFoundAndOneUnwanted,
                    oneFoundAndOneUnwanted,
                ),
            )

        val score = SearchScore(questions, maxPostings = 5)

        assertEquals(7, score.bestPossibleFound)
        assertEquals(5, score.expectedFound)
        assertEquals(8, score.expectedCount)
        assertEquals(2, score.unwantedReturned)
        assertEquals(3, score.unwantedCount)
    }

    @Test
    fun `totals unwanted postings and expect-nothing questions over all questions`() {
        val returned = listOf(ranked(KOTLIN, 1, 0.31), ranked(TECH_LEAD, 2, 0.45))
        val labeled = QuestionScore(question(), returned, returned)
        val passing = QuestionScore(nothingExpected(), emptyList(), returned)
        val failing = QuestionScore(nothingExpected(), returned, returned)
        val nothingFound = QuestionScore(question(), emptyList(), returned)

        val score = SearchScore(listOf(labeled, passing, failing, nothingFound), maxPostings = 5)

        assertEquals(1, score.unwantedReturned)
        assertEquals(2, score.unwantedCount)
        assertEquals(1, score.expectNothingPassed)
        assertEquals(2, score.expectNothingCount)
    }
}
