package hireline.webapi

import hireline.core.chat.app.ConversationDto
import hireline.core.chat.app.GetConversation
import hireline.core.chat.app.SendMessage
import hireline.core.chat.app.StartConversation
import hireline.platform.Bus
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import io.javalin.http.sse.SseClient
import io.javalin.http.sse.SseHandler
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable class StartConversationResponse(val id: String)

@Serializable class ConversationResponse(val id: String, val messages: List<MessageResponse>)

@Serializable class MessageResponse(val role: String, val text: String)

@Serializable class SendMessageRequest(val text: String)

@Serializable class TokenEvent(val text: String)

fun startConversation(ctx: Context, bus: Bus) {
    val id = bus.send<String>(StartConversation)
    ctx.status(HttpStatus.CREATED).json(StartConversationResponse(id))
}

fun getConversation(ctx: Context, bus: Bus) {
    val conversation = bus.ask<ConversationDto>(GetConversation(ctx.pathParam("id")))
    val messages = conversation.messages.map { MessageResponse(role = it.role, text = it.text) }
    ctx.json(ConversationResponse(conversation.id, messages))
}

fun sendMessage(ctx: Context, bus: Bus) {
    val conversationId = ctx.pathParam("id")
    val text = ctx.bodyAsClass(SendMessageRequest::class.java).text
    // SSE answers 200 before the first token, so a missing conversation has to fail first.
    bus.ask<ConversationDto>(GetConversation(conversationId))
    val stream = SseHandler { client ->
        bus.send<Unit>(SendMessage(conversationId, text, onToken = client::sendToken))
    }
    stream.handle(ctx)
}

private fun SseClient.sendToken(token: String) {
    sendEvent("token", Json.encodeToString(TokenEvent.serializer(), TokenEvent(token)))
}
