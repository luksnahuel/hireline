package hireline.evals.search

class QuestionScore(
    labels: SearchQuestion,
    val returned: List<RankedPosting>,
    everyPosting: List<RankedPosting>,
) {
    val question = labels.question
    val expectedCount = labels.expected.size
    val unwantedCount = labels.unwanted.size
    val expectedFound = returned.filter { it.externalId in labels.expected }
    val expectedMissing: Map<String, RankedPosting?> =
        (labels.expected - expectedFound.map { it.externalId }.toSet()).associateWith { missing ->
            everyPosting.find { it.externalId == missing }
        }
    val unwantedReturned = returned.filter { it.externalId in labels.unwanted }
    val expectsNothing = labels.expected.isEmpty()
    val passed = expectsNothing && returned.isEmpty()
}
