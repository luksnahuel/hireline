package hireline.core.chat.app

import hireline.core.chat.domain.Conversation
import hireline.core.chat.domain.ConversationRepository
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import java.time.Clock

data object StartConversation : Command<String>

class StartConversationHandler(
    private val conversations: ConversationRepository,
    private val clock: Clock,
) : CommandHandler<StartConversation, String> {
    override fun handle(command: StartConversation): String {
        val conversation = Conversation.start(clock)
        conversations.save(conversation)
        return conversation.id.toString()
    }
}
