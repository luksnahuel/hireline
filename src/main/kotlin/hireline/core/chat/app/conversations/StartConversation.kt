package hireline.core.chat.app.conversations

import hireline.core.chat.domain.conversations.Conversation
import hireline.core.chat.domain.conversations.Conversations
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import hireline.platform.bus.CreatedDto

data object StartConversation : Command<CreatedDto> {
    class Handler(private val conversations: Conversations) :
        CommandHandler<StartConversation, CreatedDto> {
        override fun handle(command: StartConversation): CreatedDto {
            val conversation = Conversation.start()
            conversations.add(conversation)
            return CreatedDto(conversation.id.toString())
        }
    }
}
