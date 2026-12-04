package hireline.platform

import io.github.cdimascio.dotenv.Dotenv
import java.time.Duration

class Settings(val database: DatabaseSettings, val http: HttpSettings, val llm: LlmSettings) {
    override fun toString() = "Settings($database, $http, $llm)"

    companion object {
        private val REQUIRED =
            listOf("DB_URL", "DB_USER", "DB_PASSWORD", "LLM_BASE_URL", "LLM_API_KEY", "LLM_MODEL")

        fun fromEnv(env: Map<String, String> = loadEnv()): Settings {
            val missing = REQUIRED.filter { env[it].isNullOrBlank() }
            require(missing.isEmpty()) {
                "Missing environment variables: ${missing.joinToString()}"
            }
            return Settings(
                DatabaseSettings(
                    url = env.getValue("DB_URL"),
                    user = env.getValue("DB_USER"),
                    password = env.getValue("DB_PASSWORD"),
                    poolSize = env.intOr("DB_POOL_SIZE", DatabaseSettings.DEFAULT_POOL_SIZE),
                ),
                HttpSettings(port = env.intOr("HTTP_PORT", HttpSettings.DEFAULT_PORT)),
                LlmSettings(
                    baseUrl = env.getValue("LLM_BASE_URL"),
                    apiKey = env.getValue("LLM_API_KEY"),
                    model = env.getValue("LLM_MODEL"),
                    connectTimeout =
                        env.secondsOr(
                            "LLM_CONNECT_TIMEOUT_SECONDS",
                            LlmSettings.DEFAULT_CONNECT_TIMEOUT,
                        ),
                    firstByteTimeout =
                        env.secondsOr(
                            "LLM_FIRST_BYTE_TIMEOUT_SECONDS",
                            LlmSettings.DEFAULT_FIRST_BYTE_TIMEOUT,
                        ),
                ),
            )
        }
    }
}

private fun Map<String, String>.intOr(name: String, default: Int): Int {
    val raw = this[name]?.takeIf { it.isNotBlank() } ?: return default
    return requireNotNull(raw.toIntOrNull()) { "$name is not a number: $raw" }
}

private fun Map<String, String>.secondsOr(name: String, default: Duration): Duration =
    Duration.ofSeconds(intOr(name, default.toSeconds().toInt()).toLong())

private fun loadEnv(): Map<String, String> =
    Dotenv.configure().ignoreIfMissing().load().entries().associate { it.key to it.value }
