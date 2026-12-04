package hireline.core.chat.domain.conversations

import hireline.core.sharedkernel.NotFoundError

class ConversationNotFoundError(id: ConversationId) :
    NotFoundError("Conversation $id does not exist")
