package hireline.http.streaming

import io.javalin.Javalin
import io.javalin.http.sse.SseClient
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.ThrowingSupplier

class SseHeartbeatTest {
    @Test
    fun `a client receives heartbeat comments while the work is silent`() {
        val heartbeat = SseHeartbeat(SHORT_INTERVAL)

        val lines = linesStreamedBy { client ->
            heartbeat.beatWhile(client) { Thread.sleep(SEVERAL_INTERVALS) }
        }

        assertTrue(lines.any(::isComment), "Expected heartbeat comments, got $lines")
    }

    @Test
    fun `once the work finishes comments stop and later events still arrive`() {
        val heartbeat = SseHeartbeat(SHORT_INTERVAL)

        val lines = linesStreamedBy { client ->
            heartbeat.beatWhile(client) { Thread.sleep(SEVERAL_INTERVALS) }
            client.sendEvent("done", "first")
            Thread.sleep(SEVERAL_INTERVALS)
            client.sendEvent("done", "second")
        }

        val afterWork = lines.dropWhile { it != "event: done" }
        assertEquals(
            listOf("event: done", "data: first", "event: done", "data: second"),
            afterWork.filter { it.isNotEmpty() },
        )
    }

    @Test
    fun `finishing the work does not wait for the next heartbeat`() {
        val heartbeat = SseHeartbeat(Duration.ofHours(1))

        val lines =
            assertTimeoutPreemptively(
                Duration.ofSeconds(5),
                ThrowingSupplier {
                    linesStreamedBy { client ->
                        heartbeat.beatWhile(client) {}
                        client.sendEvent("done", "first")
                    }
                },
            )

        assertEquals(listOf("event: done", "data: first"), lines.filter { it.isNotEmpty() })
    }

    private fun linesStreamedBy(handler: (SseClient) -> Unit): List<String> {
        val app = Javalin.create { config -> config.routes.sse("/stream", handler) }.start(0)
        try {
            val request =
                HttpRequest.newBuilder(URI("http://localhost:${app.port()}/stream"))
                    .header("Accept", "text/event-stream")
                    .build()
            return HttpClient.newHttpClient().use {
                it.send(request, BodyHandlers.ofString()).body().lines()
            }
        } finally {
            app.stop()
        }
    }

    private fun isComment(line: String) = line.startsWith(":")

    companion object {
        private val SHORT_INTERVAL = Duration.ofMillis(10)
        private val SEVERAL_INTERVALS = Duration.ofMillis(200)
    }
}
