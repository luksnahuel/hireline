package hireline.platform.llm

class LlmRateLimitedError(val body: String = "") :
    LlmError("The LLM provider rate-limited the request") {
    override val isRetryable = true
}
