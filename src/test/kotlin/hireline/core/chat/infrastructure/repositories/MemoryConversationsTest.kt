package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.Conversations
import hireline.testsupport.core.chat.conversations.MemoryConversations

class MemoryConversationsTest : ConversationsContractTest() {
    override fun conversations(): Conversations = store

    private val store = MemoryConversations()
}
