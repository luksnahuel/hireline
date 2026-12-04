package hireline.core.chat.domain

import java.time.Clock
import java.time.Instant

class Conversation(val id: ConversationId, val createdAt: Instant, messages: List<Message>) {
    private val history = messages.toMutableList()

    val messages: List<Message>
        get() = history.toList()

    fun addUserMessage(text: String, clock: Clock) = add(Role.User, text, clock)

    fun addAssistantMessage(text: String, clock: Clock) = add(Role.Assistant, text, clock)

    private fun add(role: Role, text: String, clock: Clock) {
        history += Message(MessageId.generate(), role, text, clock.instant())
    }

    companion object {
        fun start(clock: Clock) =
            Conversation(ConversationId.generate(), clock.instant(), emptyList())
    }
}
