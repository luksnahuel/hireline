package hireline.evals.search

import kotlinx.serialization.Serializable

@Serializable
data class LabeledQuestion(
    val question: String,
    val expected: List<String>,
    val unwanted: List<String>,
) {
    fun labelsMissingFrom(externalIds: Set<String>): List<String> =
        (expected + unwanted).filterNot(externalIds::contains)
}
