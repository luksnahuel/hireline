package hireline.platform.llm

class LlmProviderError(val status: Int, val body: String) :
    LlmError("The LLM provider answered $status") {
    override val isRetryable = status in SERVER_ERROR_RANGE

    companion object {
        private val SERVER_ERROR_RANGE = 500..599
    }
}
