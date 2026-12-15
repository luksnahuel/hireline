package hireline.platform.embeddings

import hireline.platform.errors.UpstreamTimeoutError

class EmbeddingsTimeoutError(cause: Throwable? = null) :
    UpstreamTimeoutError(
        clientMessage = "The embeddings provider didn't answer in time",
        message =
            if (cause?.message != null) {
                "The embeddings provider didn't answer in time: ${cause.message}"
            } else {
                "The embeddings provider didn't answer in time"
            },
        cause = cause,
    )
