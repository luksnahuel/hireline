package hireline.core.chat.domain.conversations

interface Conversations {
    fun add(conversation: Conversation)

    fun findBy(id: ConversationId): Conversation?

    fun get(id: ConversationId): Conversation = findBy(id) ?: throw ConversationNotFoundError(id)
}
