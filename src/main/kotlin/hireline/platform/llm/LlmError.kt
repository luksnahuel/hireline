package hireline.platform.llm

open class LlmError(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
