package hireline.core.chat.domain.messages

import hireline.core.sharedkernel.DomainError

class EmptyMessageError : DomainError("A message can't be empty")
