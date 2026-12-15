package hireline.platform.embeddings.openai

import hireline.platform.embeddings.EmbeddingsProviderError
import hireline.platform.embeddings.EmbeddingsRateLimitedError
import hireline.platform.errors.UpstreamError
import hireline.platform.upstream.ProviderQuota

internal class EmbeddingsErrorClassifier {
    private val providerQuota = ProviderQuota()

    fun errorFor(status: Int, body: String): UpstreamError =
        if (status == TOO_MANY_REQUESTS && !providerQuota.isExhaustedIn(body)) {
            EmbeddingsRateLimitedError(body)
        } else {
            EmbeddingsProviderError.answered(status, body)
        }

    companion object {
        private const val TOO_MANY_REQUESTS = 429
    }
}
