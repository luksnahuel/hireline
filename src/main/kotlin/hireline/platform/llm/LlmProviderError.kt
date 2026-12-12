package hireline.platform.llm

class LlmProviderError(val status: Int, val body: String) :
    LlmError("The LLM provider answered $status")
