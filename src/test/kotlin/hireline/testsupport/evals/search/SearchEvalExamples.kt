package hireline.testsupport.evals.search

import hireline.evals.search.questions.LabeledQuestion
import hireline.evals.search.scoring.RankedPosting

object SearchEvalExamples {
    const val QUESTION = "Which remote Kotlin roles are there?"
    const val NOTHING_QUESTION = "Pastry chef roles"
    const val KOTLIN = "senior-backend-engineer-kotlin-scanz-remote"
    const val AGENTS = "full-stack-senior-con-ia-agentes-bc-tecnologia-remote"
    const val TECH_LEAD = "tech-lead-full-stack-ia-agentica-bc-tecnologia-remote"

    fun question(
        question: String = QUESTION,
        expected: List<String> = listOf(KOTLIN, AGENTS),
        unwanted: List<String> = listOf(TECH_LEAD),
    ) = LabeledQuestion(question, expected, unwanted)

    fun nothingExpected() = question(NOTHING_QUESTION, emptyList(), emptyList())

    fun ranked(
        externalId: String,
        rank: Int,
        distance: Double,
        title: String = "Senior Backend Engineer",
    ) = RankedPosting(externalId, title, rank, distance)
}
