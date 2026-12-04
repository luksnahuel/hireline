package hireline.core.chat.infrastructure

import hireline.core.chat.app.ConversationDto
import hireline.core.chat.app.GetConversation
import hireline.core.chat.app.MessageDto
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.platform.bus.QueryHandler
import hireline.platform.jooq.Tables.CONVERSATIONS
import hireline.platform.jooq.Tables.MESSAGES
import org.jooq.DSLContext

class GetConversationHandler(private val database: DSLContext) :
    QueryHandler<GetConversation, ConversationDto> {
    override fun handle(query: GetConversation): ConversationDto {
        val id = ConversationId.from(query.conversationId)
        if (!database.fetchExists(CONVERSATIONS, CONVERSATIONS.ID.eq(id.value))) {
            throw ConversationNotFoundError(id)
        }
        val messages =
            database
                .select(MESSAGES.ROLE, MESSAGES.TEXT)
                .from(MESSAGES)
                .where(MESSAGES.CONVERSATION_ID.eq(id.value))
                .orderBy(MESSAGES.POSITION)
                .fetch { record ->
                    MessageDto(role = record[MESSAGES.ROLE], text = record[MESSAGES.TEXT])
                }
        return ConversationDto(id.toString(), messages)
    }
}
