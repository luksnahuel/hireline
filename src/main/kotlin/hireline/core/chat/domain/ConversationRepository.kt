package hireline.core.chat.domain

import hireline.core.sharedkernel.NotFoundError

interface ConversationRepository {
    fun save(conversation: Conversation)

    fun findBy(id: ConversationId): Conversation?

    fun get(id: ConversationId): Conversation =
        findBy(id) ?: throw NotFoundError("Conversation $id does not exist")
}
