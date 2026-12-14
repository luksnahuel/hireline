package hireline.testsupport.fixtures

import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Messages

interface RepositoryProvider {
    val conversations: Conversations
    val messages: Messages
}
