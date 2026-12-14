package hireline.platform.errors

open class UpstreamTimeoutError(
    clientMessage: String,
    message: String = clientMessage,
    cause: Throwable? = null,
) : UpstreamError(clientMessage, message, cause) {
    override val isRetryable: Boolean = true
}
