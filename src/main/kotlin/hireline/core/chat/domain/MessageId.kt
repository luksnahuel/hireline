package hireline.core.chat.domain

import hireline.core.sharedkernel.Id
import java.util.UUID

class MessageId(value: UUID) : Id(value) {
    companion object : Id.Factory<MessageId>(::MessageId)
}
