package hireline.core.chat.domain.conversations

import java.time.Clock
import java.time.Instant

class Conversation private constructor(val id: ConversationId, val createdAt: Instant) {
    fun snapshot() = Snapshot(id, createdAt)

    override fun toString() = "Conversation(id=$id, createdAt=$createdAt)"

    data class Snapshot(val id: ConversationId, val createdAt: Instant)

    companion object {
        fun start(clock: Clock) = Conversation(ConversationId.generate(), clock.instant())

        fun from(snapshot: Snapshot) = Conversation(snapshot.id, snapshot.createdAt)
    }
}
