package hireline.testsupport.fixtures

import hireline.core.chat.infrastructure.repositories.JooqConversations
import hireline.core.chat.infrastructure.repositories.JooqMessages
import org.jooq.DSLContext

class JooqRepositoryProvider(database: DSLContext) : RepositoryProvider {
    override val conversations = JooqConversations(database)
    override val messages = JooqMessages(database)
}
