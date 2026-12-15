package hireline.platform.llm

import hireline.platform.errors.UpstreamError
import hireline.platform.upstream.ProviderErrorMessage

class LlmProviderError(val status: Int, val body: String) :
    UpstreamError(
        clientMessage = "The LLM provider failed",
        message = ProviderErrorMessage("The LLM provider answered $status", body).format(),
    ) {
    override val isRetryable = status in SERVER_ERROR_RANGE

    companion object {
        private val SERVER_ERROR_RANGE = 500..599
    }
}
