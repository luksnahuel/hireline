package hireline.startup

import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class SettingsTest {
    @Test
    fun `parses defaults including 15-second SSE heartbeat and redacts secrets in toString`() {
        val settings =
            Settings.fromEnv(
                mapOf(
                    "DB_URL" to "jdbc:postgresql://localhost:5432/hireline",
                    "DB_USER" to "hireline",
                    "DB_PASSWORD" to "super-secret-db-pass",
                    "LLM_BASE_URL" to "https://api.example.com/v1",
                    "LLM_API_KEY" to "sk-super-secret-key",
                    "LLM_MODEL" to "gpt-test",
                ),
            )

        assertEquals(HttpSettings.DEFAULT_PORT, settings.http.port)
        assertEquals(Duration.ofSeconds(15), settings.http.heartbeatInterval)
        assertFalse(settings.toString().contains("super-secret-db-pass"))
        assertFalse(settings.toString().contains("sk-super-secret-key"))
    }

    @Test
    fun `overrides HTTP SSE heartbeat interval from HTTP_SSE_HEARTBEAT_SECONDS`() {
        val settings =
            Settings.fromEnv(
                mapOf(
                    "DB_URL" to "jdbc:postgresql://localhost:5432/hireline",
                    "DB_USER" to "hireline",
                    "DB_PASSWORD" to "pw",
                    "LLM_BASE_URL" to "https://api.example.com/v1",
                    "LLM_API_KEY" to "key",
                    "LLM_MODEL" to "gpt-test",
                    "HTTP_SSE_HEARTBEAT_SECONDS" to "30",
                ),
            )

        assertEquals(Duration.ofSeconds(30), settings.http.heartbeatInterval)
    }
}
