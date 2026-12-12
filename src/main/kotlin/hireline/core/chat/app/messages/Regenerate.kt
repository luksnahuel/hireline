package hireline.core.chat.app.messages

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Messages
import hireline.core.chat.domain.messages.NothingToRegenerateError
import hireline.core.chat.domain.messages.Roles
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import hireline.platform.llm.ChatClient

data class Regenerate(val conversationId: String) : Command<AnswerStream> {
    class Handler(
        private val conversations: Conversations,
        private val messages: Messages,
        private val chatClient: ChatClient,
    ) : CommandHandler<Regenerate, AnswerStream> {
        override fun handle(command: Regenerate): AnswerStream {
            val conversationId = ConversationId(command.conversationId)
            val history = messages.historyOf(conversationId)
            if (history.isEmpty()) {
                conversations.get(conversationId)
                throw NothingToRegenerateError(conversationId)
            }

            val lastMessage = history.last()
            val prompt = if (lastMessage.role == Roles.Assistant) history.dropLast(1) else history
            val tokens = chatClient.stream(chatMessagesOf(prompt))
            return AnswerStream(tokens) { text -> keepAnswer(conversationId, lastMessage, text) }
        }

        private fun keepAnswer(
            conversationId: ConversationId,
            lastMessage: Message,
            text: String,
        ): String {
            val answer = Message.fromAssistant(conversationId, text)
            if (lastMessage.role == Roles.Assistant) {
                messages.replace(lastMessage.id, answer)
            } else {
                messages.add(answer)
            }
            return answer.id.toString()
        }
    }
}
