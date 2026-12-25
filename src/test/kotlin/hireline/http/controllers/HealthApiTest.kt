package hireline.http.controllers

import hireline.HirelineApp
import hireline.platform.llm.chatcompletions.LlmSettings
import hireline.startup.DatabaseSettings
import hireline.startup.HttpSettings
import hireline.startup.Settings
import hireline.testsupport.testing.TestPostgres
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

@Tag("slow")
class HealthApiTest {
    @Test
    fun `health is 200 while Postgres is up and 503 after it stops`() {
        val postgres = TestPostgres.createContainer()
        postgres.start()
        val app =
            HirelineApp.start(
                Settings(
                    DatabaseSettings(postgres.jdbcUrl, postgres.username, postgres.password),
                    HttpSettings(port = 0),
                    LlmSettings(
                        baseUrl = "http://localhost:1",
                        apiKey = "unused",
                        model = "unused",
                    ),
                ),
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
