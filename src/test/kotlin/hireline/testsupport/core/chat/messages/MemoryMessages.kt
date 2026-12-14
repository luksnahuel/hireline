package hireline.testsupport.core.chat.messages

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.MessageId
import hireline.core.chat.domain.messages.Messages

class MemoryMessages : Messages {
    private val records = mutableListOf<Message.Snapshot>()

    override fun add(message: Message) {
        records += message.snapshot()
    }

    override fun replace(previousId: MessageId, replacement: Message) {
        val snapshot = replacement.snapshot()
        records.removeIf { it.id == previousId && it.conversationId == snapshot.conversationId }
        records += snapshot
    }

    override fun historyOf(conversationId: ConversationId): List<Message> =
        records.filter { it.conversationId == conversationId }.map(Message::from)
}
