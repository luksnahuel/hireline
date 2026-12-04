package hireline.core.chat.domain

import java.time.Instant

class Message(val id: MessageId, val role: Role, val text: String, val createdAt: Instant)
