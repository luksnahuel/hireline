package hireline.platform.llm

class LlmIncompleteAnswerError(
    message: String = "The LLM provider's stream ended before its end-of-stream marker",
    cause: Throwable? = null,
) : LlmError(message, cause) {
    override val isRetryable = false
}
