package hireline.platform.llm

import hireline.platform.errors.UpstreamError

class LlmIncompleteAnswerError(
    message: String = "The LLM provider's stream ended before its end-of-stream marker",
    cause: Throwable? = null,
) : UpstreamError(clientMessage = message, message = message, cause = cause) {
    override val isRetryable = false
}
