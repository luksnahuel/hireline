package hireline.core.chat.app.messages

import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Roles
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles

internal class ConversationPrompt private constructor(val messages: List<ChatMessage>) {
    companion object {
        fun of(instructions: ChatMessage, history: List<Message>): ConversationPrompt =
            ConversationPrompt(listOf(instructions) + history.map(::chatMessageOf))

        private fun chatMessageOf(message: Message) =
            ChatMessage(chatRoleOf(message.role), message.text)

        private fun chatRoleOf(role: Roles) =
            when (role) {
                Roles.User -> ChatRoles.User
                Roles.Assistant -> ChatRoles.Assistant
            }
    }
}
