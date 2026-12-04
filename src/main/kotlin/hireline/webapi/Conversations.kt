package hireline.webapi

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.StartConversation
import hireline.core.chat.app.messages.AnswerStream
import hireline.core.chat.app.messages.SendMessage
import hireline.platform.bus.Bus
import io.javalin.http.Context
import io.javalin.http.Header
import io.javalin.http.HttpStatus
import io.javalin.http.sse.SseClient
import io.javalin.http.sse.SseHandler
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val EVENT_STREAM = "text/event-stream"

@Serializable class SendMessageRequest(val text: String)

@Serializable class TokenEvent(val text: String)

fun startConversation(ctx: Context, bus: Bus) {
    ctx.status(HttpStatus.CREATED).json(bus.send(StartConversation))
}

fun getConversation(ctx: Context, bus: Bus) {
    ctx.json(bus.ask(GetConversation(ctx.pathParam("id"))))
}

fun sendMessage(ctx: Context, bus: Bus) {
    if (ctx.header(Header.ACCEPT)?.contains(EVENT_STREAM) != true)
        throw NotAcceptableError(EVENT_STREAM)
    val text = ctx.bodyAsClass(SendMessageRequest::class.java).text
    val answer = bus.send(SendMessage(ctx.pathParam("id"), text))
    SseHandler { client -> streamAnswer(answer, client) }.handle(ctx)
}

private fun streamAnswer(answer: AnswerStream, client: SseClient) {
    answer.use {
        while (!client.terminated()) {
            val token = answer.nextToken() ?: return
            client.sendEvent("token", Json.encodeToString(TokenEvent(token)))
        }
    }
}
