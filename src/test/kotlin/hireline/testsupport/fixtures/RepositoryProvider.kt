package hireline.testsupport.fixtures

import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Messages
import hireline.core.postings.domain.postings.Postings

interface RepositoryProvider {
    val conversations: Conversations
    val messages: Messages
    val postings: Postings
}
