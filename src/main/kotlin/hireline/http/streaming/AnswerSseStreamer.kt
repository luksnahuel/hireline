package hireline.http.streaming

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.http.errors.ErrorResponder
import hireline.platform.errors.UpstreamError
import io.javalin.http.Context
import io.javalin.http.HandlerType
import io.javalin.http.sse.SseClient
import io.javalin.http.sse.SseHandler
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class AnswerSseStreamer(
    private val errorResponder: ErrorResponder,
    private val heartbeat: SseHeartbeat,
) {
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
        try {
            answer.use {
                heartbeat.beatWhile(client) { sendTokens(client, answer) }
                if (!client.terminated()) sendDone(client, answer)
            }
        } catch (e: UpstreamError) {
            logUpstreamError(method, path, e)
            sendError(client, e)
        }
    }

    private fun sendTokens(client: SseClient, answer: AnswerStream) {
        while (!client.terminated()) {
            val token = answer.nextToken() ?: return
            send(client, "token", Json.encodeToString(TokenEvent(token)))
        }
    }

    private fun sendDone(client: SseClient, answer: AnswerStream) {
        send(client, "done", Json.encodeToString(DoneEvent(answer.messageId)))
    }

    private fun sendError(client: SseClient, error: UpstreamError) {
        send(client, "error", Json.encodeToString(errorResponder.responseOf(error)))
    }

    private fun send(client: SseClient, event: String, data: String) {
        if (!client.terminated()) {
            client.sendEvent(event, data)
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

    private val log = LoggerFactory.getLogger(AnswerSseStreamer::class.java)
}
