package hireline.evals.search

import hireline.testsupport.evals.search.SearchEvalExamples.AGENTS
import hireline.testsupport.evals.search.SearchEvalExamples.KOTLIN
import hireline.testsupport.evals.search.SearchEvalExamples.TECH_LEAD
import hireline.testsupport.evals.search.SearchEvalExamples.nothingExpected
import hireline.testsupport.evals.search.SearchEvalExamples.question
import hireline.testsupport.evals.search.SearchEvalExamples.ranked
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SearchReportTest {
    @Test
    fun `reports every question and the totals`() {
        val kotlin = ranked(KOTLIN, 1, 0.3124)
        val techLead = ranked(TECH_LEAD, 2, 0.421)
        val cutOut = ranked(AGENTS, 12, 0.5339)
        val kitchen = ranked(KOTLIN, 1, 0.481, title = "Head of Kitchen Software")
        val questions =
            listOf(
                QuestionScore(
                    question(),
                    listOf(kotlin, techLead),
                    listOf(kotlin, techLead, cutOut),
                ),
                QuestionScore(nothingExpected(), listOf(kitchen), listOf(kitchen)),
                QuestionScore(nothingExpected(), emptyList(), listOf(kitchen)),
            )

        val report = report(questions)

        assertEquals(
            """
            Which remote Kotlin roles are there?
              expected: 1 of 2
                found     #1  0.312  $KOTLIN
                missing   #12 0.534  $AGENTS   (rank without limits)
              unwanted: 1 of 1
                returned  #2  0.421  $TECH_LEAD

            Pastry chef roles
              expects nothing: FAIL
                returned  #1  0.481  Head of Kitchen Software

            Pastry chef roles
              expects nothing: PASS

            Recall at 5: 1 of 2 (50.0%), best possible 2 of 2
            Unwanted returned: 1 of 1
            Expect-nothing passed: 1 of 2
            """
                .trimIndent(),
            report,
        )
    }

    @Test
    fun `says an expected posting is not embedded when the search without limits lacks it`() {
        val unranked = QuestionScore(question(expected = listOf(AGENTS)), emptyList(), emptyList())

        val report = report(listOf(unranked))

        assertTrue(report.contains("missing   not embedded with the current model  $AGENTS"))
    }

    @Test
    fun `omits the recall percentage when no posting is expected`() {
        val passing = QuestionScore(nothingExpected(), emptyList(), emptyList())

        val report = report(listOf(passing))

        assertTrue(report.contains("Recall at 5: 0 of 0, best possible 0 of 0\n"))
    }

    @Test
    fun `says there are no questions and gives no score`() {
        val report = report(emptyList())

        assertEquals("No questions to score.", report)
    }

    private fun report(questions: List<QuestionScore>) =
        SearchReport(SearchScore(questions, maxPostings = 5)).text()
}
