package hireline.platform.llm

import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.upstream.ProviderErrorMessage

class LlmRateLimitedError(val body: String = "") :
    UpstreamRateLimitedError(
        clientMessage = "The LLM provider is temporarily rate limited",
        message = ProviderErrorMessage("The LLM provider rate-limited the request", body).format(),
    )
