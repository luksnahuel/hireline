package hireline

import hireline.platform.DatabaseSettings
import hireline.platform.HttpSettings
import hireline.platform.LlmSettings
import hireline.platform.Settings
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Clock
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HealthEndToEndTest {
    @Test
    fun `health is 200 while Postgres is up and 503 after it stops`() {
        val postgres = pgvectorContainer()
        postgres.start()
        val app =
            start(
                Settings(
                    DatabaseSettings(postgres.jdbcUrl, postgres.username, postgres.password),
                    HttpSettings(port = 0),
                    LlmSettings(
                        baseUrl = "http://localhost:1",
                        apiKey = "unused",
                        model = "unused",
                    ),
                ),
                Clock.systemUTC(),
            )
        try {
            assertEquals(200, healthStatus(app.port()))

            postgres.stop()

            assertEquals(503, healthStatus(app.port()))
        } finally {
            app.stop()
            postgres.stop()
        }
    }

    private fun healthStatus(port: Int): Int {
        val request =
            HttpRequest.newBuilder(URI("http://localhost:$port/health"))
                .timeout(Duration.ofSeconds(10))
                .build()
        return HttpClient.newHttpClient()
            .send(request, HttpResponse.BodyHandlers.discarding())
            .statusCode()
    }
}
