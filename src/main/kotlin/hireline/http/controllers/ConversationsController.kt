package hireline.http.controllers

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.StartConversation
import hireline.core.chat.app.messages.Regenerate
import hireline.core.chat.app.messages.SendMessage
import hireline.http.errors.InvalidBodyError
import hireline.http.errors.NotAcceptableError
import hireline.http.requests.SendMessageRequest
import hireline.http.streaming.AnswerSseStreamer
import hireline.platform.bus.Bus
import io.javalin.config.RoutesConfig
import io.javalin.http.Context
import io.javalin.http.Header
import io.javalin.http.HttpStatus
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class ConversationsController(
    private val bus: Bus,
    private val streamer: AnswerSseStreamer,
) {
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
        streamer.stream(ctx, answer)
    }

    private fun regenerate(ctx: Context) {
        requireEventStream(ctx)
        val answer = bus.send(Regenerate(ctx.pathParam("id")))
        streamer.stream(ctx, answer)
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

    companion object {
        private const val EVENT_STREAM = "text/event-stream"
    }
}
