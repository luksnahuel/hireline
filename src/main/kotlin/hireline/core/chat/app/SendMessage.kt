package hireline.core.chat.app

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Messages
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import java.time.Clock

class SendMessage(val conversationId: String, val text: String, val onToken: (String) -> Unit) :
    Command<Unit> {
    override fun toString() =
        "SendMessage(conversationId=$conversationId, textLength=${text.length})"
}

class SendMessageHandler(
    private val conversations: Conversations,
    private val messages: Messages,
    private val languageModel: LanguageModel,
    private val clock: Clock,
) : CommandHandler<SendMessage, Unit> {
    override fun handle(command: SendMessage) {
        val conversation = conversations.get(ConversationId.from(command.conversationId))
        messages.add(Message.fromUser(conversation.id, command.text, clock))

        val answer = languageModel.answer(messages.historyOf(conversation.id), command.onToken)
        messages.add(Message.fromAssistant(conversation.id, answer, clock))
    }
}
