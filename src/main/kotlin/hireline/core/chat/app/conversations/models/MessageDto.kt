package hireline.core.chat.app.conversations.models

import kotlinx.serialization.Serializable

@Serializable
data class MessageDto(val id: String, val role: String, val text: String, val createdAt: String)
