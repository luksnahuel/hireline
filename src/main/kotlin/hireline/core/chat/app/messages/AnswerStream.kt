package hireline.core.chat.app.messages

class AnswerStream(
    private val modelAnswer: ModelAnswer,
    private val keepAnswer: (text: String) -> String,
) : AutoCloseable {
    private val text = StringBuilder()
    private var keptAnswerId: String? = null

    fun nextToken(): String? {
        val token = modelAnswer.nextToken()
        if (token != null) {
            text.append(token)
        } else if (keptAnswerId == null) {
            keptAnswerId = keepAnswer(text.toString())
        }
        return token
    }

    val answerId: String
        get() = checkNotNull(keptAnswerId) { "The answer is kept only once it's read to its end" }

    override fun close() = modelAnswer.close()
}
