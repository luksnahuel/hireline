package hireline.core.chat.domain

import java.util.UUID

class Conversation(val id: UUID, messages: List<Message>) {
    private val history = messages.toMutableList()

    val messages: List<Message>
        get() = history.toList()

    fun addUserMessage(text: String) = add(Role.User, text)

    fun addAssistantMessage(text: String) = add(Role.Assistant, text)

    private fun add(role: Role, text: String) {
        history += Message(UUID.randomUUID(), role, text)
    }

    companion object {
        fun start() = Conversation(UUID.randomUUID(), emptyList())
    }
}
