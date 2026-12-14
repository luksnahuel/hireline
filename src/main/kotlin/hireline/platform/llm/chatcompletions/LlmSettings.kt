package hireline.platform.llm.chatcompletions

import java.time.Duration

class LlmSettings(
    baseUrl: String,
    val apiKey: String,
    val model: String,
    val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
    val firstByteTimeout: Duration = DEFAULT_FIRST_BYTE_TIMEOUT,
    val retryWaits: List<Duration> = DEFAULT_RETRY_WAITS,
) {
    val baseUrl: String = baseUrl.trim().trimEnd('/')

    override fun toString() =
        "LlmSettings(baseUrl=$baseUrl, model=$model, connectTimeout=$connectTimeout, firstByteTimeout=$firstByteTimeout, retryWaits=$retryWaits)"

    companion object {
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
        val DEFAULT_FIRST_BYTE_TIMEOUT: Duration = Duration.ofSeconds(60)
        val DEFAULT_RETRY_WAITS: List<Duration> =
            listOf(Duration.ofMillis(500), Duration.ofSeconds(2))
    }
}
