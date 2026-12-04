package hireline.core.chat.domain.messages

import hireline.core.chat.domain.conversations.ConversationId
import java.time.Clock
import java.time.Instant

class Message
private constructor(
    val id: MessageId,
    val conversationId: ConversationId,
    val role: Roles,
    val text: String,
    val createdAt: Instant,
) {
    fun snapshot() = Snapshot(id, conversationId, role, text, createdAt)

    override fun toString() =
        "Message(id=$id, conversationId=$conversationId, role=$role, textLength=${text.length})"

    data class Snapshot(
        val id: MessageId,
        val conversationId: ConversationId,
        val role: Roles,
        val text: String,
        val createdAt: Instant,
    )

    companion object {
        fun fromUser(conversationId: ConversationId, text: String, clock: Clock): Message {
            if (text.isBlank()) throw BlankMessageError()
            return Message(MessageId.generate(), conversationId, Roles.User, text, clock.instant())
        }

        fun fromAssistant(conversationId: ConversationId, text: String, clock: Clock) =
            Message(MessageId.generate(), conversationId, Roles.Assistant, text, clock.instant())

        fun from(snapshot: Snapshot) =
            Message(
                snapshot.id,
                snapshot.conversationId,
                snapshot.role,
                snapshot.text,
                snapshot.createdAt,
            )
    }
}
