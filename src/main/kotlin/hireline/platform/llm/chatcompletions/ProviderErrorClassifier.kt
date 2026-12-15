package hireline.platform.llm.chatcompletions

import hireline.platform.errors.UpstreamError
import hireline.platform.llm.LlmProviderError
import hireline.platform.llm.LlmRateLimitedError
import hireline.platform.upstream.ProviderQuota

internal class ProviderErrorClassifier {
    private val providerQuota = ProviderQuota()

    fun errorFor(status: Int, body: String): UpstreamError =
        if (status == TOO_MANY_REQUESTS && !providerQuota.isExhaustedIn(body)) {
            LlmRateLimitedError(body)
        } else {
            LlmProviderError(status, body)
        }

    companion object {
        private const val TOO_MANY_REQUESTS = 429
    }
}
