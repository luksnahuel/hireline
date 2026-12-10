package hireline.platform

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

        fun fromEnv(env: Map<String, String>): LlmSettings {
            env.requirePresent("LLM_BASE_URL", "LLM_API_KEY", "LLM_MODEL")
            return LlmSettings(
                baseUrl = env.getValue("LLM_BASE_URL"),
                apiKey = env.getValue("LLM_API_KEY"),
                model = env.getValue("LLM_MODEL"),
                connectTimeout =
                    env.secondsOr("LLM_CONNECT_TIMEOUT_SECONDS", DEFAULT_CONNECT_TIMEOUT),
                firstByteTimeout =
                    env.secondsOr("LLM_FIRST_BYTE_TIMEOUT_SECONDS", DEFAULT_FIRST_BYTE_TIMEOUT),
            )
        }
    }
}
