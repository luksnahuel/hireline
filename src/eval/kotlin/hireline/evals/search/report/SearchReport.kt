package hireline.evals.search.report

import hireline.evals.search.scoring.QuestionScore
import hireline.evals.search.scoring.RankedPosting
import hireline.evals.search.scoring.SearchScore
import java.util.Locale

class SearchReport(private val score: SearchScore) {
    fun text(): String {
        if (score.questions.isEmpty()) return "No questions to score."
        return (score.questions.map(::questionBlock) + totals()).joinToString("\n\n")
    }

    private fun questionBlock(question: QuestionScore): String {
        val lines =
            if (question.expectsNothing) expectNothingLines(question) else labelLines(question)
        return (listOf(question.question) + lines).joinToString("\n")
    }

    private fun expectNothingLines(question: QuestionScore): List<String> {
        val verdict = if (question.expectNothingPassed) "PASS" else "FAIL"
        return listOf("  expects nothing: $verdict") +
            question.returned.map { postingLine("returned", it, it.title) }
    }

    private fun labelLines(question: QuestionScore): List<String> =
        listOf("  expected: ${question.expectedFound.size} of ${question.expectedCount}") +
            question.expectedFound.map { postingLine("found", it, it.externalId) } +
            question.expectedMissing.map { (externalId, posting) ->
                missingLine(externalId, posting)
            } +
            "  unwanted: ${question.unwantedReturned.size} of ${question.unwantedCount}" +
            question.unwantedReturned.map { postingLine("returned", it, it.externalId) }

    private fun missingLine(externalId: String, posting: RankedPosting?): String {
        if (posting == null) {
            return "    missing   not embedded with the current model  $externalId"
        }
        return "${postingLine("missing", posting, externalId)}   (rank without limits)"
    }

    private fun postingLine(status: String, posting: RankedPosting, name: String) =
        String.format(
            Locale.ROOT,
            "    %-8s  #%-2d %.3f  %s",
            status,
            posting.rank,
            posting.distance,
            onOneLine(name),
        )

    private fun onOneLine(text: String) = UNPRINTABLE_OR_SPACES.replace(text, " ").trim()

    private fun totals(): String =
        listOf(
                "Recall at ${score.maxPostings}: ${score.expectedFound} of " +
                    "${score.expectedCount}${recallPercentage()}, " +
                    "best possible ${score.bestPossibleFound} of ${score.expectedCount}",
                "Unwanted returned: ${score.unwantedReturned} of ${score.unwantedCount}",
                "Expect-nothing passed: ${score.expectNothingPassed} of " +
                    "${score.expectNothingCount}",
            )
            .joinToString("\n")

    private fun recallPercentage(): String {
        if (score.expectedCount == 0) return ""
        val percentage = 100.0 * score.expectedFound / score.expectedCount
        return String.format(Locale.ROOT, " (%.1f%%)", percentage)
    }

    companion object {
        private val UNPRINTABLE_OR_SPACES = Regex("""[\s\p{Cc}\p{Cf}\p{Zl}\p{Zp}]+""")
    }
}
