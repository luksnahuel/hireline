package hireline.platform

import io.github.cdimascio.dotenv.Dotenv
import java.time.Duration

class Settings(val database: DatabaseSettings, val http: HttpSettings, val llm: LlmSettings) {
    override fun toString() = "Settings($database, $http, $llm)"

    companion object {
        fun fromEnv(env: Map<String, String> = loadEnv()): Settings =
            Settings(
                DatabaseSettings.fromEnv(env),
                HttpSettings.fromEnv(env),
                LlmSettings.fromEnv(env),
            )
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

private fun loadEnv(): Map<String, String> =
    Dotenv.configure().ignoreIfMissing().load().entries().associate { it.key to it.value }
