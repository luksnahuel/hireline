package hireline.core.chat.domain.messages

import hireline.core.chat.domain.conversations.ConversationId
import hireline.platform.time.Clock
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

    override fun equals(other: Any?) = other is Message && id == other.id

    override fun hashCode() = id.hashCode()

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
        fun fromUser(conversationId: ConversationId, text: String): Message {
            if (text.isBlank()) throw EmptyMessageError()
            return Message(MessageId(), conversationId, Roles.User, text, Clock.now())
        }

        fun fromAssistant(conversationId: ConversationId, text: String): Message {
            if (text.isBlank()) throw EmptyMessageError()
            return Message(MessageId(), conversationId, Roles.Assistant, text, Clock.now())
        }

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
