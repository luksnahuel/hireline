package hireline.webapi

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.StartConversation
import hireline.core.chat.app.messages.AnswerStream
import hireline.core.chat.app.messages.SendMessage
import hireline.platform.bus.Bus
import io.javalin.config.RoutesConfig
import io.javalin.http.Context
import io.javalin.http.Header
import io.javalin.http.HttpStatus
import io.javalin.http.sse.SseClient
import io.javalin.http.sse.SseHandler
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val EVENT_STREAM = "text/event-stream"

class ConversationsController(private val bus: Bus) {
    fun registerRoutes(routes: RoutesConfig) {
        routes.post("/conversations", ::startConversation)
        routes.get("/conversations/{id}", ::getConversation)
        routes.post("/conversations/{id}/messages", ::sendMessage)
    }

    private fun startConversation(ctx: Context) {
        ctx.status(HttpStatus.CREATED).json(bus.send(StartConversation))
    }

    private fun getConversation(ctx: Context) {
        ctx.json(bus.ask(GetConversation(ctx.pathParam("id"))))
    }

    private fun sendMessage(ctx: Context) {
        if (ctx.header(Header.ACCEPT)?.contains(EVENT_STREAM) != true) {
            throw NotAcceptableError(EVENT_STREAM)
        }
        val request = sendMessageRequestOf(ctx)
        val answer = bus.send(SendMessage(ctx.pathParam("id"), request.text))
        SseHandler { client -> streamAnswer(answer, client) }.handle(ctx)
    }

    private fun sendMessageRequestOf(ctx: Context): SendMessageRequest =
        try {
            Json.decodeFromString(SendMessageRequest.serializer(), ctx.body())
        } catch (e: SerializationException) {
            throw MalformedBodyError(e)
        }

    private fun streamAnswer(answer: AnswerStream, client: SseClient) {
        answer.use {
            while (!client.terminated()) {
                val token = answer.nextToken()
                if (token == null) {
                    client.sendEvent("done", Json.encodeToString(DoneEvent(answer.messageId)))
                    return
                }
                client.sendEvent("token", Json.encodeToString(TokenEvent(token)))
            }
        }
    }

    @Serializable private class SendMessageRequest(val text: String)

    @Serializable private class TokenEvent(val text: String)

    @Serializable private class DoneEvent(val messageId: String)
}
