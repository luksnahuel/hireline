package hireline.platform.llm.chatcompletions

import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles
import kotlinx.serialization.Serializable

@Serializable
internal class ChatCompletionRequest(
    val model: String,
    val stream: Boolean,
    val messages: List<Message>,
) {
    constructor(
        model: String,
        messages: List<ChatMessage>,
    ) : this(model, stream = true, messages = messages.map { Message(it.role, it.content) })

    @Serializable class Message(val role: ChatRoles, val content: String)
}
