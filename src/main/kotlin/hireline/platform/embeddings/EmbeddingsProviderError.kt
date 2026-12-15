package hireline.platform.embeddings

import hireline.platform.errors.UpstreamError
import hireline.platform.upstream.ProviderErrorMessage

class EmbeddingsProviderError
private constructor(message: String, override val isRetryable: Boolean, cause: Throwable?) :
    UpstreamError(clientMessage = CLIENT_MESSAGE, message = message, cause = cause) {
    companion object {
        private const val CLIENT_MESSAGE = "The embeddings provider failed"
        private val SERVER_ERROR_RANGE = 500..599

        fun answered(status: Int, body: String) =
            EmbeddingsProviderError(
                ProviderErrorMessage("The embeddings provider answered $status", body).format(),
                isRetryable = status in SERVER_ERROR_RANGE,
                cause = null,
            )

        fun unreachable(cause: Throwable) =
            EmbeddingsProviderError(
                "The embeddings provider could not be reached: ${cause.message}",
                isRetryable = true,
                cause = cause,
            )

        fun unusableAnswer(reason: String, cause: Throwable? = null) =
            EmbeddingsProviderError(
                "The embeddings provider sent an unusable answer: $reason",
                isRetryable = false,
                cause = cause,
            )
    }
}
