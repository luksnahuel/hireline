package hireline.platform.errors

open class UpstreamError(
    val clientMessage: String,
    message: String = clientMessage,
    cause: Throwable? = null,
) : RuntimeException(message, cause) {
    open val isRetryable: Boolean = false
}
