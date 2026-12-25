package hireline.startup

import hireline.platform.embeddings.openai.EmbeddingSettings
import hireline.platform.llm.chatcompletions.LlmSettings
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SettingsTest {
    @Test
    fun `individual secret-bearing Settings classes redact secrets in toString`() {
        val db =
            DatabaseSettings("jdbc:postgresql://localhost:5432/hireline", "user", "db-secret-42")
        val llm = LlmSettings("https://llm.example/v1", "sk-llm-secret-99", "gpt-test")
        val embeddings =
            EmbeddingSettings("https://emb.example/v1", "sk-emb-secret-77", "text-embedding-3")

        assertFalse(db.toString().contains("db-secret-42"))
        assertFalse(llm.toString().contains("sk-llm-secret-99"))
        assertFalse(embeddings.toString().contains("sk-emb-secret-77"))
    }

    @Test
    fun `loads database and embedding settings without any LLM settings`() {
        val env =
            Env(
                mapOf(
                    "DB_URL" to "jdbc:postgresql://localhost:5432/hireline",
                    "DB_USER" to "hireline",
                    "DB_PASSWORD" to "pw",
                    "EMBEDDING_MODEL" to "text-embedding-3-large",
                ),
            )

        val database = DatabaseSettings.fromEnv(env)
        val embeddings = Settings.embeddingSettingsFromEnv(env)

        assertEquals("jdbc:postgresql://localhost:5432/hireline", database.url)
        assertEquals("text-embedding-3-large", embeddings.model)
    }

    @Test
    fun `parses defaults including 15-second SSE heartbeat, embeddings, Get on Board, and redacts secrets in toString`() {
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
        assertEquals(Settings.DEFAULT_EMBEDDING_BASE_URL, settings.embeddings.baseUrl)
        assertEquals(Settings.DEFAULT_EMBEDDING_API_KEY, settings.embeddings.apiKey)
        assertEquals(Settings.DEFAULT_EMBEDDING_MODEL, settings.embeddings.model)
        assertEquals(
            EmbeddingSettings.DEFAULT_EXPECTED_DIMENSIONS,
            settings.embeddings.expectedDimensions,
        )
        assertEquals(EmbeddingSettings.DEFAULT_BATCH_SIZE, settings.embeddings.batchSize)
        assertNull(settings.getOnBoard.baseUrl)
        assertFalse(settings.toString().contains("super-secret-db-pass"))
        assertFalse(settings.toString().contains("sk-super-secret-key"))
        assertFalse(settings.toString().contains("ollama"))
    }

    @Test
    fun `overrides HTTP SSE heartbeat interval, embedding settings, and Get on Board base URL from env`() {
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
                    "EMBEDDING_BASE_URL" to "https://embeddings.internal/v1/",
                    "EMBEDDING_API_KEY" to "emb-super-secret-token",
                    "EMBEDDING_MODEL" to "text-embedding-3-large",
                    "EMBEDDING_DIMENSIONS" to "1536",
                    "EMBEDDING_BATCH_SIZE" to "16",
                    "EMBEDDING_CONNECT_TIMEOUT_SECONDS" to "5",
                    "EMBEDDING_REQUEST_TIMEOUT_SECONDS" to "45",
                    "GETONBOARD_BASE_URL" to "https://staging.getonbrd.com/",
                ),
            )

        assertEquals(Duration.ofSeconds(30), settings.http.heartbeatInterval)
        assertEquals("https://embeddings.internal/v1", settings.embeddings.baseUrl)
        assertEquals("emb-super-secret-token", settings.embeddings.apiKey)
        assertEquals("text-embedding-3-large", settings.embeddings.model)
        assertEquals(1536, settings.embeddings.expectedDimensions)
        assertEquals(16, settings.embeddings.batchSize)
        assertEquals(Duration.ofSeconds(5), settings.embeddings.connectTimeout)
        assertEquals(Duration.ofSeconds(45), settings.embeddings.requestTimeout)
        assertEquals("https://staging.getonbrd.com", settings.getOnBoard.baseUrl)
        assertFalse(settings.toString().contains("emb-super-secret-token"))
    }
}
