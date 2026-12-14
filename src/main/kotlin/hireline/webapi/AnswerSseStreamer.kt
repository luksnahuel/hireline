package hireline.webapi

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.platform.errors.UpstreamError
import hireline.webapi.models.DoneEvent
import hireline.webapi.models.TokenEvent
import io.javalin.http.Context
import io.javalin.http.HandlerType
import io.javalin.http.sse.SseClient
import io.javalin.http.sse.SseHandler
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class AnswerSseStreamer(
    private val errorResponder: ErrorResponder,
    private val heartbeatInterval: Duration,
) {
    init {
        require(heartbeatInterval > Duration.ZERO) {
            "heartbeatInterval must be positive: $heartbeatInterval"
        }
    }

    fun stream(ctx: Context, answer: AnswerStream) {
        val method = ctx.method()
        val path = ctx.path()
        SseHandler { client -> streamTo(client, method, path, answer) }.handle(ctx)
    }

    private fun streamTo(
        client: SseClient,
        method: HandlerType,
        path: String,
        answer: AnswerStream,
    ) {
        client.onClose { answer.close() }
        val writeLock = Any()
        val streaming = AtomicBoolean(true)
        val heartbeat = startHeartbeat(client, writeLock, streaming)
        try {
            answer.use {
                while (!client.terminated()) {
                    val token = answer.nextToken()
                    if (token == null) {
                        streaming.set(false)
                        send(
                            client,
                            writeLock,
                            "done",
                            Json.encodeToString(DoneEvent(answer.messageId)),
                        )
                        return
                    }
                    send(client, writeLock, "token", Json.encodeToString(TokenEvent(token)))
                }
            }
        } catch (e: UpstreamError) {
            streaming.set(false)
            logUpstreamError(method, path, e)
            send(
                client,
                writeLock,
                "error",
                Json.encodeToString(errorResponder.responseOf(e)),
            )
        } finally {
            streaming.set(false)
            heartbeat.interrupt()
            heartbeat.join()
        }
    }

    private fun logUpstreamError(method: HandlerType, path: String, error: UpstreamError) {
        log.atWarn()
            .setCause(error.cause)
            .log(
                "Upstream error while streaming {} {}: {} - {}",
                method,
                path,
                error.javaClass.simpleName,
                error.message,
            )
    }

    private fun send(client: SseClient, writeLock: Any, event: String, data: String) {
        synchronized(writeLock) {
            if (!client.terminated()) {
                client.sendEvent(event, data)
            }
        }
    }

    private fun startHeartbeat(
        client: SseClient,
        writeLock: Any,
        streaming: AtomicBoolean,
    ): Thread = Thread.startVirtualThread {
        while (streaming.get() && !client.terminated()) {
            try {
                Thread.sleep(heartbeatInterval.toMillis())
            } catch (_: InterruptedException) {
                return@startVirtualThread
            }
            synchronized(writeLock) {
                if (streaming.get() && !client.terminated()) {
                    client.sendComment("")
                }
            }
        }
    }

    private val log = LoggerFactory.getLogger(AnswerSseStreamer::class.java)
}
