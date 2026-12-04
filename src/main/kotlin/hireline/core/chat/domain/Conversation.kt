package hireline.core.chat.domain

import java.time.Clock
import java.time.Instant
import java.util.UUID

class Conversation(val id: UUID, val createdAt: Instant, messages: List<Message>) {
    private val history = messages.toMutableList()

    val messages: List<Message>
        get() = history.toList()

    fun addUserMessage(text: String, clock: Clock) = add(Role.User, text, clock)

    fun addAssistantMessage(text: String, clock: Clock) = add(Role.Assistant, text, clock)

    private fun add(role: Role, text: String, clock: Clock) {
        history += Message(UUID.randomUUID(), role, text, clock.instant())
    }

    companion object {
        fun start(clock: Clock) = Conversation(UUID.randomUUID(), clock.instant(), emptyList())
    }
}
