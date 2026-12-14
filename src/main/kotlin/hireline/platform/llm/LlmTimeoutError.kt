package hireline.platform.llm

import hireline.platform.errors.UpstreamTimeoutError

class LlmTimeoutError(cause: Throwable? = null) :
    UpstreamTimeoutError(
        clientMessage = "The LLM provider didn't answer in time",
        message =
            if (cause?.message != null) {
                "The LLM provider didn't answer in time: ${cause.message}"
            } else {
                "The LLM provider didn't answer in time"
            },
        cause = cause,
    )
