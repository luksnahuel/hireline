package hireline.evals.search.scoring

import hireline.testsupport.evals.search.SearchEvalExamples.AGENTS
import hireline.testsupport.evals.search.SearchEvalExamples.KOTLIN
import hireline.testsupport.evals.search.SearchEvalExamples.TECH_LEAD
import hireline.testsupport.evals.search.SearchEvalExamples.nothingExpected
import hireline.testsupport.evals.search.SearchEvalExamples.question
import hireline.testsupport.evals.search.SearchEvalExamples.ranked
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QuestionScoreTest {
    @Test
    fun `counts both expected postings when both are returned, with their ranks and distances`() {
        val returned = listOf(ranked(KOTLIN, 1, 0.31), ranked(AGENTS, 2, 0.42))

        val score = QuestionScore(question(), returned, returned)

        assertEquals(2, score.expectedCount)
        assertEquals(returned, score.expectedFound)
        assertEquals(emptyMap<String, RankedPosting?>(), score.expectedMissing)
    }

    @Test
    fun `names the missing expected posting and where it ranks without limits`() {
        val found = ranked(KOTLIN, 1, 0.31)
        val cutOut = ranked(AGENTS, 8, 0.53)

        val score = QuestionScore(question(), listOf(found), listOf(found, cutOut))

        assertEquals(listOf(found), score.expectedFound)
        assertEquals(mapOf(AGENTS to cutOut), score.expectedMissing)
    }

    @Test
    fun `names and counts an unwanted posting that came back beside the expected ones`() {
        val unwanted = ranked(TECH_LEAD, 3, 0.44)
        val returned = listOf(ranked(KOTLIN, 1, 0.31), ranked(AGENTS, 2, 0.42), unwanted)

        val score = QuestionScore(question(), returned, returned)

        assertEquals(2, score.expectedFound.size)
        assertEquals(listOf(unwanted), score.unwantedReturned)
    }

    @Test
    fun `does not count an unwanted posting that only the search without limits finds`() {
        val expected = listOf(ranked(KOTLIN, 1, 0.31), ranked(AGENTS, 2, 0.42))
        val unwantedBeyondLimit = ranked(TECH_LEAD, 3, 0.58)

        val score = QuestionScore(question(), expected, expected + unwantedBeyondLimit)

        assertEquals(emptyList<RankedPosting>(), score.unwantedReturned)
        assertEquals(1, score.unwantedCount)
    }

    @Test
    fun `does not pass a question that expects postings when nothing comes back`() {
        val beyondLimit = ranked(KOTLIN, 1, 0.71)

        val score = QuestionScore(question(), emptyList(), listOf(beyondLimit))

        assertFalse(score.expectsNothing)
        assertFalse(score.expectNothingPassed)
    }

    @Test
    fun `passes a question that expects nothing when nothing comes back`() {
        val beyondLimit = ranked(KOTLIN, 1, 0.71)

        val score = QuestionScore(nothingExpected(), emptyList(), listOf(beyondLimit))

        assertTrue(score.expectNothingPassed)
    }

    @Test
    fun `fails a question that expects nothing when a posting comes back`() {
        val returned = listOf(ranked(KOTLIN, 1, 0.48))

        val score = QuestionScore(nothingExpected(), returned, returned)

        assertFalse(score.expectNothingPassed)
        assertEquals(returned, score.returned)
    }
}
