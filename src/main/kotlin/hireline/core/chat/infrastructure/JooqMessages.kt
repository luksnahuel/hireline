package hireline.core.chat.infrastructure

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.MessageId
import hireline.core.chat.domain.messages.Messages
import hireline.core.chat.domain.messages.Roles
import hireline.platform.jooq.Tables.MESSAGES
import hireline.platform.jooq.tables.records.MessagesRecord
import java.time.ZoneOffset
import org.jooq.DSLContext
import org.jooq.impl.DSL.coalesce
import org.jooq.impl.DSL.max
import org.jooq.impl.DSL.select
import org.jooq.impl.DSL.value

class JooqMessages(private val database: DSLContext) : Messages {
    override fun add(message: Message) {
        val snapshot = message.snapshot()
        val conversationId = snapshot.conversationId.value
        database
            .insertInto(
                MESSAGES,
                MESSAGES.ID,
                MESSAGES.CONVERSATION_ID,
                MESSAGES.POSITION,
                MESSAGES.ROLE,
                MESSAGES.TEXT,
                MESSAGES.CREATED_AT,
            )
            .select(
                select(
                        value(snapshot.id.value),
                        value(conversationId),
                        coalesce(max(MESSAGES.POSITION).plus(1), 0),
                        value(columnValueOf(snapshot.role)),
                        value(snapshot.text),
                        value(snapshot.createdAt.atOffset(ZoneOffset.UTC)),
                    )
                    .from(MESSAGES)
                    .where(MESSAGES.CONVERSATION_ID.eq(conversationId)),
            )
            .execute()
    }

    override fun historyOf(conversationId: ConversationId): List<Message> =
        database
            .selectFrom(MESSAGES)
            .where(MESSAGES.CONVERSATION_ID.eq(conversationId.value))
            .orderBy(MESSAGES.POSITION)
            .fetch(::messageOf)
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
