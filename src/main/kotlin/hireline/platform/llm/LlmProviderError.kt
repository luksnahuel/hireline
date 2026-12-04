package hireline.platform.llm

class LlmProviderError(val status: Int, val body: String) :
    RuntimeException("The LLM provider answered $status: $body")
