package hireline.testsupport.fixtures

import hireline.core.chat.infrastructure.repositories.JooqConversations
import hireline.core.chat.infrastructure.repositories.JooqMessages
import hireline.core.postings.infrastructure.repositories.JooqPostings
import org.jooq.DSLContext

class JooqRepositoryProvider(database: DSLContext) : RepositoryProvider {
    override val conversations = JooqConversations(database)
    override val messages = JooqMessages(database)
    override val postings = JooqPostings(database)
}
