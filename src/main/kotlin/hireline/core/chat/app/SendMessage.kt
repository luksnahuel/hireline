package hireline.core.chat.app

import hireline.core.chat.domain.ConversationId
import hireline.core.chat.domain.ConversationRepository
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import java.time.Clock

class SendMessage(val conversationId: String, val text: String, val onToken: (String) -> Unit) :
    Command<Unit> {
    override fun toString() =
        "SendMessage(conversationId=$conversationId, textLength=${text.length})"
}

class SendMessageHandler(
    private val conversations: ConversationRepository,
    private val languageModel: LanguageModel,
    private val clock: Clock,
) : CommandHandler<SendMessage, Unit> {
    override fun handle(command: SendMessage) {
        val conversation = conversations.get(ConversationId.from(command.conversationId))
        conversation.addUserMessage(command.text, clock)
        conversations.save(conversation)

        val answer = languageModel.answer(conversation.messages, command.onToken)
        conversation.addAssistantMessage(answer, clock)
        conversations.save(conversation)
    }
}
