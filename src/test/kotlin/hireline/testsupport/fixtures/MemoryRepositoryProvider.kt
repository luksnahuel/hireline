package hireline.testsupport.fixtures

import hireline.testsupport.core.chat.conversations.MemoryConversations
import hireline.testsupport.core.chat.messages.MemoryMessages

class MemoryRepositoryProvider : RepositoryProvider {
    override val conversations = MemoryConversations()
    override val messages = MemoryMessages()
}
