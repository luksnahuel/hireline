package hireline.core.chat.domain

import hireline.core.sharedkernel.NotFoundError
import java.util.UUID

interface ConversationRepository {
    fun save(conversation: Conversation)

    fun findBy(id: UUID): Conversation?

    fun get(id: UUID): Conversation =
        findBy(id) ?: throw NotFoundError("Conversation $id does not exist")
}
