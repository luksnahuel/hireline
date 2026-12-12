package hireline.core.chat.infrastructure.queries

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.models.ConversationDto
import hireline.core.chat.app.conversations.models.MessageDto
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.infrastructure.jooq.generated.Tables.CONVERSATIONS
import hireline.infrastructure.jooq.generated.Tables.MESSAGES
import hireline.platform.bus.QueryHandler
import java.util.UUID
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL.multiset
import org.jooq.impl.DSL.select

class GetConversationHandler(private val database: DSLContext) :
    QueryHandler<GetConversation, ConversationDto> {
    override fun handle(query: GetConversation): ConversationDto {
        val id = ConversationId(query.conversationId)
        return database
            .select(CONVERSATIONS.ID, messagesOf(CONVERSATIONS.ID))
            .from(CONVERSATIONS)
            .where(CONVERSATIONS.ID.eq(id.value))
            .fetchOne { (conversationId, messages) ->
                ConversationDto(conversationId.toString(), messages)
            } ?: throw ConversationNotFoundError(id)
    }

    private fun messagesOf(conversationId: Field<UUID>): Field<List<MessageDto>> =
        multiset(
                select(MESSAGES.ID, MESSAGES.ROLE, MESSAGES.TEXT, MESSAGES.CREATED_AT)
                    .from(MESSAGES)
                    .where(MESSAGES.CONVERSATION_ID.eq(conversationId))
                    .orderBy(MESSAGES.SEQUENCE),
            )
            .convertFrom { records ->
                records.map { (id, role, text, createdAt) ->
                    MessageDto(id.toString(), role, text, createdAt.toInstant().toString())
                }
            }
}
