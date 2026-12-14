package hireline.testsupport

import hireline.core.chat.infrastructure.repositories.JooqConversations
import hireline.core.chat.infrastructure.repositories.JooqMessages
import org.jooq.DSLContext

class JooqChatRepositories(database: DSLContext) : ChatRepositories {
    override val conversations = JooqConversations(database)
    override val messages = JooqMessages(database)
}
