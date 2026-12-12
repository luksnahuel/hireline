package hireline.core.chat.domain.messages

import hireline.core.chat.domain.conversations.ConversationId

interface Messages {
    fun add(message: Message)

    fun replace(previousId: MessageId, replacement: Message)

    fun historyOf(conversationId: ConversationId): List<Message>
}
