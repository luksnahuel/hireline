package hireline.core.chat.app.messages

import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Roles
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles

internal fun chatMessagesOf(messages: List<Message>): List<ChatMessage> = messages.map { message ->
    ChatMessage(chatRoleOf(message.role), message.text)
}

private fun chatRoleOf(role: Roles) =
    when (role) {
        Roles.User -> ChatRoles.User
        Roles.Assistant -> ChatRoles.Assistant
    }
