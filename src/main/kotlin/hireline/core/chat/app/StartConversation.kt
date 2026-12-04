package hireline.core.chat.app

import hireline.core.chat.domain.conversations.Conversation
import hireline.core.chat.domain.conversations.Conversations
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import java.time.Clock

data object StartConversation : Command<String>

class StartConversationHandler(
    private val conversations: Conversations,
    private val clock: Clock,
) : CommandHandler<StartConversation, String> {
    override fun handle(command: StartConversation): String {
        val conversation = Conversation.start(clock)
        conversations.add(conversation)
        return conversation.id.toString()
    }
}
