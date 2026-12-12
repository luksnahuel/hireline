package hireline.webapi

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.StartConversation
import hireline.core.chat.app.messages.Regenerate
import hireline.core.chat.app.messages.SendMessage
import hireline.core.chat.app.messages.models.AnswerStream
import hireline.platform.bus.Bus
import hireline.platform.llm.LlmError
import hireline.webapi.models.DoneEvent
import hireline.webapi.models.SendMessageRequest
import hireline.webapi.models.TokenEvent
import io.javalin.config.RoutesConfig
import io.javalin.http.Context
import io.javalin.http.Header
import io.javalin.http.HttpStatus
import io.javalin.http.sse.SseClient
import io.javalin.http.sse.SseHandler
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class ConversationsController(private val bus: Bus) {
    fun registerRoutes(routes: RoutesConfig) {
        routes.post("/conversations", ::startConversation)
        routes.get("/conversations/{id}", ::getConversation)
        routes.post("/conversations/{id}/messages", ::sendMessage)
        routes.post("/conversations/{id}/regenerate", ::regenerate)
    }

    private fun startConversation(ctx: Context) {
        ctx.status(HttpStatus.CREATED).json(bus.send(StartConversation))
    }

    private fun getConversation(ctx: Context) {
        ctx.json(bus.ask(GetConversation(ctx.pathParam("id"))))
    }

    private fun sendMessage(ctx: Context) {
        requireEventStream(ctx)
        val request = sendMessageRequestOf(ctx)
        val answer = bus.send(SendMessage(ctx.pathParam("id"), request.text))
        SseHandler { client -> streamAnswer(answer, client) }.handle(ctx)
    }

    private fun regenerate(ctx: Context) {
        requireEventStream(ctx)
        val answer = bus.send(Regenerate(ctx.pathParam("id")))
        SseHandler { client -> streamAnswer(answer, client) }.handle(ctx)
    }

    private fun requireEventStream(ctx: Context) {
        if (ctx.header(Header.ACCEPT)?.contains(EVENT_STREAM) != true) {
            throw NotAcceptableError(EVENT_STREAM)
        }
    }

    private fun sendMessageRequestOf(ctx: Context): SendMessageRequest =
        try {
            Json.decodeFromString(SendMessageRequest.serializer(), ctx.body())
        } catch (e: SerializationException) {
            throw InvalidBodyError(e)
        }

    private fun streamAnswer(answer: AnswerStream, client: SseClient) {
        client.onClose { answer.close() }
        val streaming = AtomicBoolean(true)
        val heartbeat = startHeartbeat(client, streaming)
        try {
            answer.use {
                while (!client.terminated()) {
                    val token = answer.nextToken()
                    if (token == null) {
                        streaming.set(false)
                        if (!client.terminated()) {
                            client.sendEvent(
                                "done",
                                Json.encodeToString(DoneEvent(answer.messageId)),
                            )
                        }
                        return
                    }
                    client.sendEvent("token", Json.encodeToString(TokenEvent(token)))
                }
            }
        } catch (e: LlmError) {
            if (!client.terminated()) {
                client.sendEvent("error", Json.encodeToString(errorResponseOf(e)))
            }
        } finally {
            streaming.set(false)
            heartbeat.interrupt()
            heartbeat.join()
        }
    }

    private fun startHeartbeat(client: SseClient, streaming: AtomicBoolean): Thread =
        Thread.startVirtualThread {
            while (streaming.get() && !client.terminated()) {
                try {
                    Thread.sleep(HEARTBEAT_INTERVAL.toMillis())
                } catch (_: InterruptedException) {
                    return@startVirtualThread
                }
                if (streaming.get() && !client.terminated()) {
                    client.sendComment("")
                }
            }
        }

    companion object {
        private const val EVENT_STREAM = "text/event-stream"
        private val HEARTBEAT_INTERVAL: Duration = Duration.ofMillis(200)
    }
}
