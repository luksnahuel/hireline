package hireline.testsupport.fixtures

import hireline.testsupport.core.chat.conversations.MemoryConversations
import hireline.testsupport.core.chat.messages.MemoryMessages
import hireline.testsupport.core.postings.postings.MemoryPostings

class MemoryRepositoryProvider : RepositoryProvider {
    override val conversations = MemoryConversations()
    override val messages = MemoryMessages()
    override val postings = MemoryPostings()
}
