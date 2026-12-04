package hireline.core.chat.app

import hireline.platform.bus.Query

data class GetConversation(val conversationId: String) : Query<ConversationDto>

data class ConversationDto(val id: String, val messages: List<MessageDto>)

data class MessageDto(val role: String, val text: String)
