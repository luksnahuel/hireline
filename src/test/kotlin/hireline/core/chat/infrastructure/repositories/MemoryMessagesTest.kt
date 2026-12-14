package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Messages
import hireline.testsupport.core.chat.conversations.MemoryConversations
import hireline.testsupport.core.chat.messages.MemoryMessages

class MemoryMessagesTest : MessagesContractTest() {
    override fun conversations(): Conversations = conversationStore

    override fun messages(): Messages = messageStore

    private val conversationStore = MemoryConversations()
    private val messageStore = MemoryMessages()
}
