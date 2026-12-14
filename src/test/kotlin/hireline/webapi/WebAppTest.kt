package hireline.webapi

import hireline.core.chat.app.conversations.StartConversation
import hireline.platform.bus.Bus
import hireline.webapi.models.ErrorResponse
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.postgresql.ds.PGSimpleDataSource

class WebAppTest {
    @Test
    fun `an unhandled exception returns 500 without leaking its message`() {
        val bus = Bus()
        bus.register(StartConversation::class) { throw RuntimeException("secret db password") }
        val app = WebApp(PGSimpleDataSource(), bus).start(0)
        try {
            val request =
                HttpRequest.newBuilder(URI("http://localhost:${app.port()}/conversations"))
                    .POST(BodyPublishers.noBody())
                    .build()

            val response = HttpClient.newHttpClient().send(request, BodyHandlers.ofString())

            assertEquals(500, response.statusCode())
            val body = Json.decodeFromString<ErrorResponse>(response.body())
            assertEquals("InternalServerError", body.error)
            assertEquals("Internal server error", body.message)
        } finally {
            app.stop()
        }
    }

    @Test
    fun `a malformed request body returns 400 with InvalidBodyError`() {
        val app = WebApp(PGSimpleDataSource(), Bus()).start(0)
        try {
            val request =
                HttpRequest.newBuilder(
                        URI("http://localhost:${app.port()}/conversations/any/messages"),
                    )
                    .header("Accept", "text/event-stream")
                    .header("Content-Type", "application/json")
                    .POST(BodyPublishers.ofString("{not json"))
                    .build()

            val response = HttpClient.newHttpClient().send(request, BodyHandlers.ofString())

            assertEquals(400, response.statusCode())
            val body = Json.decodeFromString<ErrorResponse>(response.body())
            assertEquals("InvalidBodyError", body.error)
        } finally {
            app.stop()
        }
    }
}
