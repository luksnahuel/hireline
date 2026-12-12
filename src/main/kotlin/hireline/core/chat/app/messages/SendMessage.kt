package hireline.core.chat.app.messages

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Messages
import hireline.core.chat.domain.messages.Roles
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import hireline.platform.llm.ChatClient
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles

data class SendMessage(val conversationId: String, val text: String) : Command<AnswerStream> {
    override fun toString() =
        "SendMessage(conversationId=$conversationId, textLength=${text.length})"

    class Handler(
        private val messages: Messages,
        private val chatClient: ChatClient,
    ) : CommandHandler<SendMessage, AnswerStream> {
        override fun handle(command: SendMessage): AnswerStream {
            val conversationId = ConversationId(command.conversationId)
            messages.add(Message.fromUser(conversationId, command.text))

            val tokens = chatClient.stream(messages.historyOf(conversationId).map(::chatMessageOf))
            return AnswerStream(tokens) { text -> keepAnswer(conversationId, text) }
        }

        private fun keepAnswer(conversationId: ConversationId, text: String): String {
            val answer = Message.fromAssistant(conversationId, text)
            messages.add(answer)
            return answer.id.toString()
        }

        private fun chatMessageOf(message: Message) =
            ChatMessage(chatRoleOf(message.role), message.text)

        private fun chatRoleOf(role: Roles) =
            when (role) {
                Roles.User -> ChatRoles.User
                Roles.Assistant -> ChatRoles.Assistant
            }
    }
}
