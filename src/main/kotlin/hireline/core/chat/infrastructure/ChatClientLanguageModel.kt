package hireline.core.chat.infrastructure

import hireline.core.chat.app.LanguageModel
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Roles
import hireline.platform.llm.ChatClient
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles

class ChatClientLanguageModel(private val chat: ChatClient) : LanguageModel {
    override fun answer(history: List<Message>, onToken: (String) -> Unit): String {
        chat.stream(history.map(::chatMessageOf)).use { tokens ->
            val answer = StringBuilder()
            while (true) {
                val token = tokens.nextToken() ?: return answer.toString()
                answer.append(token)
                onToken(token)
            }
        }
    }
}

private fun chatMessageOf(message: Message) = ChatMessage(chatRoleOf(message.role), message.text)

private fun chatRoleOf(role: Roles) =
    when (role) {
        Roles.User -> ChatRoles.User
        Roles.Assistant -> ChatRoles.Assistant
    }
