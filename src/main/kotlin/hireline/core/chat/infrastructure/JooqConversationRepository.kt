package hireline.core.chat.infrastructure

import hireline.core.chat.domain.Conversation
import hireline.core.chat.domain.ConversationRepository
import hireline.core.chat.domain.Message
import hireline.core.chat.domain.Role
import hireline.platform.jooq.Tables.CONVERSATIONS
import hireline.platform.jooq.Tables.MESSAGES
import java.util.UUID
import org.jooq.DSLContext

class JooqConversationRepository(private val database: DSLContext) : ConversationRepository {
    override fun save(conversation: Conversation) {
        database.transaction { transaction ->
            val db = transaction.dsl()
            db.insertInto(CONVERSATIONS)
                .set(CONVERSATIONS.ID, conversation.id)
                .onConflict(CONVERSATIONS.ID)
                .doNothing()
                .execute()
            conversation.messages.forEachIndexed { position, message ->
                db.insertInto(MESSAGES)
                    .set(MESSAGES.ID, message.id)
                    .set(MESSAGES.CONVERSATION_ID, conversation.id)
                    .set(MESSAGES.POSITION, position)
                    .set(MESSAGES.ROLE, columnValueOf(message.role))
                    .set(MESSAGES.TEXT, message.text)
                    .onConflict(MESSAGES.ID)
                    .doNothing()
                    .execute()
            }
        }
    }

    override fun findBy(id: UUID): Conversation? {
        if (!database.fetchExists(CONVERSATIONS, CONVERSATIONS.ID.eq(id))) return null
        val messages =
            database
                .selectFrom(MESSAGES)
                .where(MESSAGES.CONVERSATION_ID.eq(id))
                .orderBy(MESSAGES.POSITION)
                .fetch { record -> Message(record.id, roleOf(record.role), record.text) }
        return Conversation(id, messages)
    }
}

private fun columnValueOf(role: Role) =
    when (role) {
        Role.User -> "user"
        Role.Assistant -> "assistant"
    }

private fun roleOf(columnValue: String) =
    when (columnValue) {
        "user" -> Role.User
        "assistant" -> Role.Assistant
        else -> throw IllegalStateException("messages.role holds an unknown role: $columnValue")
    }
