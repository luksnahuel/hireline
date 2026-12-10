package hireline.core.chat.domain.messages

import hireline.core.sharedkernel.Id
import java.util.UUID

class MessageId : Id {
    constructor() : super()

    constructor(raw: String) : super(raw)

    constructor(value: UUID) : super(value)
}
