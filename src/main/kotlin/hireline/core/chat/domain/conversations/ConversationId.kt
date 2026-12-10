package hireline.core.chat.domain.conversations

import hireline.core.sharedkernel.Id
import java.util.UUID

class ConversationId : Id {
    constructor() : super()

    constructor(raw: String) : super(raw)

    constructor(value: UUID) : super(value)
}
