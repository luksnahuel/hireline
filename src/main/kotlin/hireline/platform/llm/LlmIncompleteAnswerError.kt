package hireline.platform.llm

class LlmIncompleteAnswerError(
    message: String = "The LLM provider's stream ended before its end-of-stream marker",
) : RuntimeException(message)
