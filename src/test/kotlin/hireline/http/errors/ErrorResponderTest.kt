package hireline.http.errors

import hireline.http.json.KotlinxJsonMapper
import hireline.testsupport.testing.LogCapture
import io.javalin.Javalin
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.slf4j.event.Level

class ErrorResponderTest {
    @Test
    fun `an unhandled exception logs an error with its cause and returns a redacted 500 response`() {
        val app =
            Javalin.create { config ->
                    config.jsonMapper(KotlinxJsonMapper)
                    config.routes.get("/failing") { throw RuntimeException("secret db password") }
                    ErrorResponder().registerExceptions(config.routes)
                }
                .start(0)
        try {
            val request =
                HttpRequest.newBuilder(URI("http://localhost:${app.port()}/failing")).GET().build()

            val (response, logs) =
                LogCapture.capture(ErrorResponder::class) {
                    HttpClient.newHttpClient().use { it.send(request, BodyHandlers.ofString()) }
                }

            assertEquals(500, response.statusCode())
            val body = Json.decodeFromString<ErrorResponse>(response.body())
            assertEquals("InternalServerError", body.error)
            assertEquals("Internal server error", body.message)
            assertFalse(response.body().contains("secret db password"))
            val entry = logs.single()
            assertEquals(Level.ERROR, entry.level)
            assertTrue(entry.message.contains("GET"))
            assertTrue(entry.message.contains("/failing"))
            assertEquals(RuntimeException::class.java.name, entry.throwable?.className)
            assertEquals("secret db password", entry.throwable?.message)
        } finally {
            app.stop()
        }
    }
}
