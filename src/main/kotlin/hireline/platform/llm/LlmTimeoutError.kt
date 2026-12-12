package hireline.platform.llm

import java.net.http.HttpTimeoutException

class LlmTimeoutError(cause: HttpTimeoutException) :
    LlmError("The LLM provider didn't answer in time: ${cause.message}", cause)
