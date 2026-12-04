package hireline.core.chat.domain

import java.util.UUID

class Message(val id: UUID, val role: Role, val text: String)
