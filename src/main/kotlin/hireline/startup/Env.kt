package hireline.startup

import io.github.cdimascio.dotenv.Dotenv
import java.time.Duration

internal class Env(private val values: Map<String, String>) {
    fun requirePresent(vararg names: String) {
        val missing = names.filter { values[it].isNullOrBlank() }
        require(missing.isEmpty()) { "Missing environment variables: ${missing.joinToString()}" }
    }

    fun getValue(name: String): String = values.getValue(name)

    fun stringOrNull(name: String): String? = values[name]?.takeIf { it.isNotBlank() }

    fun stringOr(name: String, default: String): String = stringOrNull(name) ?: default

    fun intOr(name: String, default: Int): Int {
        val raw = values[name]?.takeIf { it.isNotBlank() } ?: return default
        return requireNotNull(raw.toIntOrNull()) { "$name is not a number: $raw" }
    }

    fun secondsOr(name: String, default: Duration): Duration =
        Duration.ofSeconds(intOr(name, default.toSeconds().toInt()).toLong())

    companion object {
        fun load(): Env =
            Env(
                Dotenv.configure().ignoreIfMissing().load().entries().associate {
                    it.key to it.value
                },
            )
    }
}
