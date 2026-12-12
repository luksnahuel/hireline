package hireline.platform.llm.chatcompletions

import java.time.Duration

class LlmSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
    val firstByteTimeout: Duration = DEFAULT_FIRST_BYTE_TIMEOUT,
) {
    override fun toString() =
        "LlmSettings(baseUrl=$baseUrl, model=$model, connectTimeout=$connectTimeout, firstByteTimeout=$firstByteTimeout)"

    companion object {
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
        val DEFAULT_FIRST_BYTE_TIMEOUT: Duration = Duration.ofSeconds(60)
    }
}
