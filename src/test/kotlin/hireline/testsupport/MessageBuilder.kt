package hireline.testsupport

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.MessageId
import hireline.core.chat.domain.messages.Roles
import java.time.Instant

class MessageBuilder(
    var conversationId: ConversationId = ConversationId(),
    persist: ((Message) -> Unit)? = null,
) : PersistentBuilder<Message>(persist) {
    var id: MessageId = MessageId()
    var role: Roles = Roles.User
    var text: String = MessageExamples.HIRING_BRIEF
    var createdAt: Instant = MessageExamples.DEFAULT_CREATED_AT

    override fun create(): Message =
        Message.from(Message.Snapshot(id, conversationId, role, text, createdAt))
}
