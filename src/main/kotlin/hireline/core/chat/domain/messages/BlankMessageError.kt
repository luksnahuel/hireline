package hireline.core.chat.domain.messages

import hireline.core.sharedkernel.DomainError

class BlankMessageError : DomainError("A message can't be blank")
