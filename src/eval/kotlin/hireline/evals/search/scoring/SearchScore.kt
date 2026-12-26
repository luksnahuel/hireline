package hireline.evals.search.scoring

class SearchScore(val questions: List<QuestionScore>, val maxPostings: Int) {
    val expectedFound = questions.sumOf { it.expectedFound.size }
    val expectedCount = questions.sumOf { it.expectedCount }
    val bestPossibleFound = questions.sumOf { minOf(it.expectedCount, maxPostings) }
    val unwantedReturned = questions.sumOf { it.unwantedReturned.size }
    val unwantedCount = questions.sumOf { it.unwantedCount }
    val expectNothingPassed = questions.count { it.expectNothingPassed }
    val expectNothingCount = questions.count { it.expectsNothing }
}
