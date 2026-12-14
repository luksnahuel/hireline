package hireline.testsupport

import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Messages

interface ChatRepositories {
    val conversations: Conversations
    val messages: Messages
}
