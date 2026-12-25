package hireline.core.chat.app.messages

import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.TokenStream

internal class NonBlankAnswer(private val tokens: TokenStream) : TokenStream {
    private var hasText = false

    override fun nextToken(): String? {
        val token = tokens.nextToken()
        if (token == null) {
            requireText()
        } else if (token.isNotBlank()) {
            hasText = true
        }
        return token
    }

    override fun close() = tokens.close()

    private fun requireText() {
        if (!hasText) {
            throw LlmIncompleteAnswerError(
                "The answer had no text left once its citations were resolved",
            )
        }
    }
}
