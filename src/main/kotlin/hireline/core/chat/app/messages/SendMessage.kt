package hireline.core.chat.app.messages

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Messages
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import java.time.Clock

data class SendMessage(val conversationId: String, val text: String) : Command<AnswerStream> {
    override fun toString() =
        "SendMessage(conversationId=$conversationId, textLength=${text.length})"

    class Handler(
        private val conversations: Conversations,
        private val messages: Messages,
        private val languageModel: LanguageModel,
        private val clock: Clock,
    ) : CommandHandler<SendMessage, AnswerStream> {
        override fun handle(command: SendMessage): AnswerStream {
            val conversation = conversations.get(ConversationId.from(command.conversationId))
            messages.add(Message.fromUser(conversation.id, command.text, clock))

            val modelAnswer = languageModel.answer(messages.historyOf(conversation.id))
            return AnswerStream(modelAnswer) { text -> keepAnswer(conversation.id, text) }
        }

        private fun keepAnswer(conversationId: ConversationId, text: String): String {
            val answer = Message.fromAssistant(conversationId, text, clock)
            messages.add(answer)
            return answer.id.toString()
        }
    }
}
