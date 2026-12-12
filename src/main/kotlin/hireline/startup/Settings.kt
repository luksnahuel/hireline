package hireline.startup

import hireline.platform.llm.chatcompletions.LlmSettings
import io.github.cdimascio.dotenv.Dotenv
import java.time.Duration

class Settings(val database: DatabaseSettings, val http: HttpSettings, val llm: LlmSettings) {
    override fun toString() = "Settings($database, $http, $llm)"

    companion object {
        fun fromEnv(env: Map<String, String> = loadEnv()): Settings =
            Settings(
                DatabaseSettings.fromEnv(env),
                HttpSettings.fromEnv(env),
                llmSettingsFromEnv(env),
            )

        private fun llmSettingsFromEnv(env: Map<String, String>): LlmSettings {
            env.requirePresent("LLM_BASE_URL", "LLM_API_KEY", "LLM_MODEL")
            return LlmSettings(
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
            )
        }

        private fun loadEnv(): Map<String, String> =
            Dotenv.configure().ignoreIfMissing().load().entries().associate { it.key to it.value }
    }
}

internal fun Map<String, String>.requirePresent(vararg names: String) {
    val missing = names.filter { this[it].isNullOrBlank() }
    require(missing.isEmpty()) { "Missing environment variables: ${missing.joinToString()}" }
}

internal fun Map<String, String>.intOr(name: String, default: Int): Int {
    val raw = this[name]?.takeIf { it.isNotBlank() } ?: return default
    return requireNotNull(raw.toIntOrNull()) { "$name is not a number: $raw" }
}

internal fun Map<String, String>.secondsOr(name: String, default: Duration): Duration =
    Duration.ofSeconds(intOr(name, default.toSeconds().toInt()).toLong())
