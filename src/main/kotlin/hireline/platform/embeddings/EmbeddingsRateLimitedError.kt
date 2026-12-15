package hireline.platform.embeddings

import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.upstream.ProviderErrorMessage

class EmbeddingsRateLimitedError(val body: String = "") :
    UpstreamRateLimitedError(
        clientMessage = "The embeddings provider is temporarily rate limited",
        message =
            ProviderErrorMessage("The embeddings provider rate-limited the request", body).format(),
    )
