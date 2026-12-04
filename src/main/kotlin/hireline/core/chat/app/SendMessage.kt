package hireline.core.chat.app

import hireline.core.chat.domain.ConversationRepository
import java.util.UUID

class SendMessage(val conversationId: String, val text: String, val onToken: (String) -> Unit)

class SendMessageHandler(
    private val conversations: ConversationRepository,
    private val languageModel: LanguageModel,
) {
    fun handle(command: SendMessage) {
        val conversation = conversations.get(UUID.fromString(command.conversationId))
        conversation.addUserMessage(command.text)
        conversations.save(conversation)

        val answer = languageModel.answer(conversation.messages, command.onToken)
        conversation.addAssistantMessage(answer)
        conversations.save(conversation)
    }
}
