package hireline.core.chat.domain.conversations

import hireline.platform.time.Clock
import java.time.Instant

class Conversation private constructor(val id: ConversationId, val createdAt: Instant) {
    fun snapshot() = Snapshot(id, createdAt)

    override fun equals(other: Any?) = other is Conversation && id == other.id

    override fun hashCode() = id.hashCode()

    override fun toString() = "Conversation(id=$id, createdAt=$createdAt)"

    data class Snapshot(val id: ConversationId, val createdAt: Instant)

    companion object {
        fun start() = Conversation(ConversationId(), Clock.now())

        fun from(snapshot: Snapshot) = Conversation(snapshot.id, snapshot.createdAt)
    }
}
