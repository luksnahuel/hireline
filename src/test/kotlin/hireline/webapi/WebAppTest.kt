package hireline.webapi

import hireline.core.chat.app.conversations.StartConversation
import hireline.core.chat.app.messages.SendMessage
import hireline.core.chat.app.messages.models.AnswerStream
import hireline.platform.bus.Bus
import hireline.platform.errors.UpstreamError
import hireline.platform.llm.TokenStream
import hireline.webapi.models.ErrorResponse
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.PrintStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import java.nio.charset.StandardCharsets
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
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

    @ParameterizedTest(
        name =
            "pre-first-token UpstreamError {0} logs diagnostics while returning generic clientMessage",
    )
    @MethodSource("preFirstTokenUpstreamErrors")
    fun `pre-first-token UpstreamError logs diagnostics while returning generic clientMessage`(
        error: UpstreamError,
    ) {
        val bus = Bus()
        bus.register(StartConversation::class) { throw error }
        val app = WebApp(PGSimpleDataSource(), bus).start(0)
        try {
            val request =
                HttpRequest.newBuilder(URI("http://localhost:${app.port()}/conversations"))
                    .POST(BodyPublishers.noBody())
                    .build()

            val (response, logs) =
                captureStderr {
                    HttpClient.newHttpClient().use { it.send(request, BodyHandlers.ofString()) }
                }

            assertEquals(502, response.statusCode())
            val body = Json.decodeFromString<ErrorResponse>(response.body())
            assertEquals("UpstreamError", body.error)
            assertEquals(error.clientMessage, body.message)
            assertFalse(response.body().contains("edge-eu-1"))
            assertTrue(logs.contains("WARN"), "Expected WARN log, got:\n$logs")
            assertTrue(logs.contains("ErrorResponder"), "Expected ErrorResponder log, got:\n$logs")
            assertTrue(logs.contains("UpstreamError"), "Expected error class in logs:\n$logs")
            assertTrue(
                logs.contains(requireNotNull(error.message)),
                "Expected diagnostic message in logs:\n$logs",
            )
            error.cause?.message?.let { causeMessage ->
                assertFalse(response.body().contains(causeMessage))
                assertTrue(logs.contains(causeMessage), "Expected cause in logs:\n$logs")
            }
        } finally {
            app.stop()
        }
    }

    @ParameterizedTest(
        name =
            "mid-stream UpstreamError {0} logs diagnostics before emitting redacted SSE error event",
    )
    @MethodSource("midStreamUpstreamErrors")
    fun `mid-stream UpstreamError logs diagnostics before emitting redacted SSE error event`(
        error: UpstreamError,
    ) {
        val bus = Bus()
        bus.register(SendMessage::class) {
            val failingTokens =
                object : TokenStream {
                    override fun nextToken(): String? = throw error

                    override fun close() {}
                }
            AnswerStream(failingTokens) { error("answer should not be saved") }
        }
        val app = WebApp(PGSimpleDataSource(), bus).start(0)
        try {
            val request =
                HttpRequest.newBuilder(
                        URI("http://localhost:${app.port()}/conversations/any/messages"),
                    )
                    .header("Accept", "text/event-stream")
                    .header("Content-Type", "application/json")
                    .POST(BodyPublishers.ofString("""{"text":"Draft a role summary"}"""))
                    .build()

            val (response, logs) =
                captureStderr {
                    HttpClient.newHttpClient().use { it.send(request, BodyHandlers.ofString()) }
                }

            assertEquals(200, response.statusCode())
            assertTrue(response.body().contains("event: error"))
            assertTrue(response.body().contains(error.clientMessage))
            assertFalse(response.body().contains("edge-eu-2"))
            assertTrue(logs.contains("WARN"), "Expected WARN log, got:\n$logs")
            assertTrue(
                logs.contains("AnswerSseStreamer"),
                "Expected AnswerSseStreamer log, got:\n$logs",
            )
            assertTrue(logs.contains("UpstreamError"), "Expected error class in logs:\n$logs")
            assertTrue(
                logs.contains(requireNotNull(error.message)),
                "Expected diagnostic message in logs:\n$logs",
            )
            error.cause?.message?.let { causeMessage ->
                assertFalse(response.body().contains(causeMessage))
                assertTrue(logs.contains(causeMessage), "Expected cause in logs:\n$logs")
            }
        } finally {
            app.stop()
        }
    }

    private fun <T> captureStderr(block: () -> T): Pair<T, String> {
        val original = System.err
        val buffer = ByteArrayOutputStream()
        val capture = PrintStream(buffer, true, StandardCharsets.UTF_8)
        System.setErr(capture)
        return try {
            val result = block()
            capture.flush()
            result to buffer.toString(StandardCharsets.UTF_8)
        } finally {
            System.setErr(original)
        }
    }

    companion object {
        @JvmStatic
        fun preFirstTokenUpstreamErrors() =
            listOf(
                Named.of(
                    "with cause",
                    UpstreamError(
                        clientMessage = "The LLM provider failed",
                        message = "The LLM provider answered 502: bad gateway from edge-eu-1",
                        cause = IOException("upstream gateway reset connection"),
                    ),
                ),
                Named.of(
                    "without cause",
                    UpstreamError(
                        clientMessage = "The LLM provider failed",
                        message = "The LLM provider answered 401: invalid key on edge-eu-1",
                    ),
                ),
            )

        @JvmStatic
        fun midStreamUpstreamErrors() =
            listOf(
                Named.of(
                    "with cause",
                    UpstreamError(
                        clientMessage = "The LLM provider's stream ended unexpectedly",
                        message = "Upstream SSE socket dropped on edge-eu-2",
                        cause = IOException("Connection reset by peer"),
                    ),
                ),
                Named.of(
                    "without cause",
                    UpstreamError(
                        clientMessage = "The LLM provider's stream ended unexpectedly",
                        message = "Upstream stream truncated without done marker on edge-eu-2",
                    ),
                ),
            )
    }
}
