package hireline.platform.llm

class LlmTimeoutError(cause: Throwable? = null) :
    LlmError(
        if (cause?.message != null) {
            "The LLM provider didn't answer in time: ${cause.message}"
        } else {
            "The LLM provider didn't answer in time"
        },
        cause,
    ) {
    override val isRetryable = true
}
