package hireline.evals.search.scoring

import hireline.evals.search.questions.LabeledQuestion

class QuestionScore(
    labeledQuestion: LabeledQuestion,
    val returned: List<RankedPosting>,
    everyPosting: List<RankedPosting>,
) {
    val question = labeledQuestion.question
    val expectedCount = labeledQuestion.expected.size
    val unwantedCount = labeledQuestion.unwanted.size
    val expectedFound = returned.filter { it.externalId in labeledQuestion.expected }
    val expectedMissing: Map<String, RankedPosting?> =
        (labeledQuestion.expected - expectedFound.map { it.externalId }.toSet()).associateWith {
            missing ->
            everyPosting.find { it.externalId == missing }
        }
    val unwantedReturned = returned.filter { it.externalId in labeledQuestion.unwanted }
    val expectsNothing = labeledQuestion.expected.isEmpty()
    val expectNothingPassed = expectsNothing && returned.isEmpty()
}
