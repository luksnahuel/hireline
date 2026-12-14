package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.Conversations
import hireline.testsupport.testing.DbTestExtension
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.extension.RegisterExtension

@Tag("slow")
class JooqConversationsTest : ConversationsContractTest() {
    override fun conversations(): Conversations = db.repositories.conversations

    @JvmField @RegisterExtension val db = DbTestExtension()
}
