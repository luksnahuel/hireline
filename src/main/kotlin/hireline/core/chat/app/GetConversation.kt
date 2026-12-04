package hireline.core.chat.app

data class GetConversation(val conversationId: String)

data class ConversationDto(val id: String, val messages: List<MessageDto>)

data class MessageDto(val role: String, val text: String)
