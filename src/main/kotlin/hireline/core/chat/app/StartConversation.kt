package hireline.core.chat.app

import hireline.core.chat.domain.Conversation
import hireline.core.chat.domain.ConversationRepository

data object StartConversation

class StartConversationHandler(private val conversations: ConversationRepository) {
    fun handle(command: StartConversation): String {
        val conversation = Conversation.start()
        conversations.save(conversation)
        return conversation.id.toString()
    }
}
