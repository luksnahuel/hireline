package hireline.testsupport.core.chat.conversations

import hireline.core.chat.domain.conversations.Conversation
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.Conversations

class MemoryConversations : Conversations {
    private val records = LinkedHashMap<ConversationId, Conversation.Snapshot>()

    override fun add(conversation: Conversation) {
        val snapshot = conversation.snapshot()
        records[snapshot.id] = snapshot
    }

    override fun findBy(id: ConversationId): Conversation? = records[id]?.let(Conversation::from)
}
