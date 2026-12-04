package hireline.platform.llm

class LlmIncompleteAnswerError :
    RuntimeException("The LLM provider's stream ended before its end-of-stream marker")
