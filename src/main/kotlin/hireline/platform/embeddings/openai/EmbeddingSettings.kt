package hireline.platform.embeddings.openai

import java.time.Duration

class EmbeddingSettings(
    baseUrl: String,
    val apiKey: String,
    val model: String,
    val expectedDimensions: Int = DEFAULT_EXPECTED_DIMENSIONS,
    val batchSize: Int = DEFAULT_BATCH_SIZE,
    val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
    val requestTimeout: Duration = DEFAULT_REQUEST_TIMEOUT,
    val retryDelays: List<Duration> = DEFAULT_RETRY_DELAYS,
) {
    val baseUrl: String = baseUrl.trim().trimEnd('/')

    init {
        require(expectedDimensions > 0) { "expectedDimensions must be positive" }
        require(batchSize > 0) { "batchSize must be positive" }
    }

    override fun toString() =
        "EmbeddingSettings(baseUrl=$baseUrl, model=$model, expectedDimensions=$expectedDimensions, " +
            "batchSize=$batchSize, connectTimeout=$connectTimeout, requestTimeout=$requestTimeout, " +
            "retryDelays=$retryDelays)"

    companion object {
        const val DEFAULT_EXPECTED_DIMENSIONS = 1024
        const val DEFAULT_BATCH_SIZE = 32
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
        val DEFAULT_REQUEST_TIMEOUT: Duration = Duration.ofSeconds(60)
        val DEFAULT_RETRY_DELAYS: List<Duration> =
            listOf(Duration.ofMillis(500), Duration.ofSeconds(2))
    }
}
