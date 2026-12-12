package hireline.core.chat.app.messages.models

import hireline.platform.llm.TokenStream

class AnswerStream(
    private val tokens: TokenStream,
    private val keepAnswer: (text: String) -> String,
) : AutoCloseable {
    private val text = StringBuilder()
    private var keptMessageId: String? = null

    fun nextToken(): String? {
        val token = tokens.nextToken()
        if (token != null) {
            text.append(token)
        } else if (keptMessageId == null) {
            keptMessageId = keepAnswer(text.toString())
        }
        return token
    }

    val messageId: String
        get() = checkNotNull(keptMessageId) { "The answer is kept only once it's read to its end" }

    override fun close() = tokens.close()
}
