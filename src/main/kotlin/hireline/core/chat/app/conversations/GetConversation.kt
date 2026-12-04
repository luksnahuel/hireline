package hireline.core.chat.app.conversations

import hireline.core.chat.app.conversations.models.ConversationDto
import hireline.platform.bus.Query

data class GetConversation(val conversationId: String) : Query<ConversationDto>
