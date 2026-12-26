package hireline.evals.search.questions

class StaleLabelsError(val labelsByQuestion: Map<String, List<String>>) :
    RuntimeException(
        "Stale labels, no stored posting has these external ids:\n" +
            labelsByQuestion.entries.joinToString("\n") { (question, labels) ->
                "  $question: ${labels.joinToString()}"
            },
    )
