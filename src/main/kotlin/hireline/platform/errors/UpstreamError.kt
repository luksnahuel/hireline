package hireline.platform.errors

open class UpstreamError(
    val clientMessage: String,
    message: String = clientMessage,
    cause: Throwable? = null,
    open val isRetryable: Boolean = false,
) : RuntimeException(message, cause)
