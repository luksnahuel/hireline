package hireline.core.chat.domain.messages

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.sharedkernel.DomainError

class NothingToRegenerateError(id: ConversationId) :
    DomainError("Conversation $id has no messages to regenerate")
