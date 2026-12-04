package hireline.core.chat.app.conversations.models

import kotlinx.serialization.Serializable

@Serializable data class ConversationDto(val id: String, val messages: List<MessageDto>)
