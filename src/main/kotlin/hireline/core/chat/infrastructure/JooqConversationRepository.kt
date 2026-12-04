package hireline.core.chat.infrastructure

import hireline.core.chat.domain.Conversation
import hireline.core.chat.domain.ConversationId
import hireline.core.chat.domain.ConversationRepository
import hireline.core.chat.domain.Message
import hireline.core.chat.domain.MessageId
import hireline.core.chat.domain.Role
import hireline.platform.jooq.Tables.CONVERSATIONS
import hireline.platform.jooq.Tables.MESSAGES
import java.time.Instant
import java.time.ZoneOffset
import org.jooq.DSLContext

class JooqConversationRepository(private val database: DSLContext) : ConversationRepository {
    override fun save(conversation: Conversation) {
        database.transaction { transaction ->
            val db = transaction.dsl()
            db.insertInto(CONVERSATIONS)
                .set(CONVERSATIONS.ID, conversation.id.value)
                .set(CONVERSATIONS.CREATED_AT, columnValueOf(conversation.createdAt))
                .onConflict(CONVERSATIONS.ID)
                .doNothing()
                .execute()
            conversation.messages.forEachIndexed { position, message ->
                db.insertInto(MESSAGES)
                    .set(MESSAGES.ID, message.id.value)
                    .set(MESSAGES.CONVERSATION_ID, conversation.id.value)
                    .set(MESSAGES.POSITION, position)
                    .set(MESSAGES.ROLE, columnValueOf(message.role))
                    .set(MESSAGES.TEXT, message.text)
                    .set(MESSAGES.CREATED_AT, columnValueOf(message.createdAt))
                    .onConflict(MESSAGES.ID)
                    .doNothing()
                    .execute()
            }
        }
    }

    override fun findBy(id: ConversationId): Conversation? {
        val conversation =
            database.fetchOne(CONVERSATIONS, CONVERSATIONS.ID.eq(id.value)) ?: return null
        val messages =
            database
                .selectFrom(MESSAGES)
                .where(MESSAGES.CONVERSATION_ID.eq(id.value))
                .orderBy(MESSAGES.POSITION)
                .fetch { record ->
                    Message(
                        MessageId(record.id),
                        roleOf(record.role),
                        record.text,
                        record.createdAt.toInstant(),
                    )
                }
        return Conversation(id, conversation.createdAt.toInstant(), messages)
    }
}

private fun columnValueOf(instant: Instant) = instant.atOffset(ZoneOffset.UTC)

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
