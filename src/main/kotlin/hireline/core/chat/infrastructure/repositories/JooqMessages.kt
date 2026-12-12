package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.MessageId
import hireline.core.chat.domain.messages.Messages
import hireline.core.chat.domain.messages.Roles
import hireline.infrastructure.jooq.generated.Tables.MESSAGES
import hireline.infrastructure.jooq.generated.tables.records.MessagesRecord
import java.time.ZoneOffset
import org.jooq.DSLContext
import org.jooq.exception.DataAccessException
import org.postgresql.util.PSQLException

class JooqMessages(private val database: DSLContext) : Messages {
    override fun add(message: Message) {
        insert(database, message)
    }

    override fun replace(previousId: MessageId, replacement: Message) {
        database.transaction { configuration ->
            val tx = configuration.dsl()
            tx.deleteFrom(MESSAGES)
                .where(
                    MESSAGES.ID.eq(previousId.value)
                        .and(MESSAGES.CONVERSATION_ID.eq(replacement.conversationId.value)),
                )
                .execute()
            insert(tx, replacement)
        }
    }

    override fun historyOf(conversationId: ConversationId): List<Message> =
        database
            .selectFrom(MESSAGES)
            .where(MESSAGES.CONVERSATION_ID.eq(conversationId.value))
            .orderBy(MESSAGES.SEQUENCE)
            .fetch(::messageOf)

    private fun insert(dsl: DSLContext, message: Message) {
        val snapshot = message.snapshot()
        try {
            dsl.insertInto(MESSAGES)
                .set(MESSAGES.ID, snapshot.id.value)
                .set(MESSAGES.CONVERSATION_ID, snapshot.conversationId.value)
                .set(MESSAGES.ROLE, columnValueOf(snapshot.role))
                .set(MESSAGES.TEXT, snapshot.text)
                .set(MESSAGES.CREATED_AT, snapshot.createdAt.atOffset(ZoneOffset.UTC))
                .execute()
        } catch (e: DataAccessException) {
            if (e.isMissingConversation()) {
                throw ConversationNotFoundError(snapshot.conversationId)
            }
            throw e
        }
    }

    private fun DataAccessException.isMissingConversation(): Boolean {
        if (sqlState() != POSTGRES_FOREIGN_KEY_VIOLATION) return false
        val pgError = getCause(PSQLException::class.java) ?: return false
        return pgError.serverErrorMessage?.constraint == CONVERSATION_FK_CONSTRAINT
    }

    private fun messageOf(record: MessagesRecord) =
        Message.from(
            Message.Snapshot(
                MessageId(record.id),
                ConversationId(record.conversationId),
                roleOf(record.role),
                record.text,
                record.createdAt.toInstant(),
            ),
        )

    private fun columnValueOf(role: Roles) =
        when (role) {
            Roles.User -> "user"
            Roles.Assistant -> "assistant"
        }

    private fun roleOf(columnValue: String) =
        when (columnValue) {
            "user" -> Roles.User
            "assistant" -> Roles.Assistant
            else -> throw IllegalStateException("messages.role holds an unknown role: $columnValue")
        }

    companion object {
        private const val POSTGRES_FOREIGN_KEY_VIOLATION = "23503"
        private const val CONVERSATION_FK_CONSTRAINT = "messages_conversation_id_fkey"
    }
}
