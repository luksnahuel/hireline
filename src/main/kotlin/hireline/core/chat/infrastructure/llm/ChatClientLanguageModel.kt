package hireline.core.chat.infrastructure.llm

import hireline.core.chat.app.messages.LanguageModel
import hireline.core.chat.app.messages.ModelAnswer
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Roles
import hireline.platform.llm.ChatClient
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles

class ChatClientLanguageModel(private val chat: ChatClient) : LanguageModel {
    override fun answer(history: List<Message>): ModelAnswer {
        val tokens = chat.stream(history.map(::chatMessageOf))
        return object : ModelAnswer {
            override fun nextToken() = tokens.nextToken()

            override fun close() = tokens.close()
        }
    }
}

private fun chatMessageOf(message: Message) = ChatMessage(chatRoleOf(message.role), message.text)

private fun chatRoleOf(role: Roles) =
    when (role) {
        Roles.User -> ChatRoles.User
        Roles.Assistant -> ChatRoles.Assistant
    }
