package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.Conversation
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.Conversations
import hireline.infrastructure.jooq.generated.Tables.CONVERSATIONS
import java.time.ZoneOffset
import org.jooq.DSLContext

class JooqConversations(private val database: DSLContext) : Conversations {
    override fun add(conversation: Conversation) {
        val snapshot = conversation.snapshot()
        database
            .insertInto(CONVERSATIONS)
            .set(CONVERSATIONS.ID, snapshot.id.value)
            .set(CONVERSATIONS.CREATED_AT, snapshot.createdAt.atOffset(ZoneOffset.UTC))
            .execute()
    }

    override fun findBy(id: ConversationId): Conversation? =
        database.fetchOne(CONVERSATIONS, CONVERSATIONS.ID.eq(id.value))?.let { record ->
            Conversation.from(
                Conversation.Snapshot(ConversationId(record.id), record.createdAt.toInstant()),
            )
        }
}
