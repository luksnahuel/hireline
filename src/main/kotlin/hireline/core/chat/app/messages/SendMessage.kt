package hireline.core.chat.app.messages

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Messages
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import hireline.platform.llm.ChatClient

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

            val prompt = ConversationPrompt.of(messages.historyOf(conversationId))
            val tokens = chatClient.stream(prompt.messages)
            return AnswerStream(tokens) { text -> keepAnswer(conversationId, text) }
        }

        private fun keepAnswer(conversationId: ConversationId, text: String): String {
            val answer = Message.fromAssistant(conversationId, text)
            messages.add(answer)
            return answer.id.toString()
        }
    }
}
