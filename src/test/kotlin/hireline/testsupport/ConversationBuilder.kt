package hireline.testsupport

import hireline.core.chat.domain.conversations.Conversation
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Roles
import java.time.Instant

class ConversationBuilder(
    persist: ((Conversation) -> Unit)? = null,
    private val persistMessage: ((Message) -> Unit)? = null,
) : PersistentBuilder<Conversation>(persist) {
    var id: ConversationId = ConversationId()
    var createdAt: Instant = ConversationExamples.DEFAULT_CREATED_AT

    fun message(configure: MessageBuilder.() -> Unit) {
        child({ conversation -> MessageBuilder(conversation.id, persistMessage) }, configure)
    }

    fun userMessage(
        text: String = MessageExamples.HIRING_BRIEF,
        configure: MessageBuilder.() -> Unit = {},
    ) {
        message {
            role = Roles.User
            this.text = text
            configure()
        }
    }

    fun assistantMessage(
        text: String = MessageExamples.ASSISTANT_CLARIFICATION,
        configure: MessageBuilder.() -> Unit = {},
    ) {
        message {
            role = Roles.Assistant
            this.text = text
            configure()
        }
    }

    override fun create(): Conversation = Conversation.from(Conversation.Snapshot(id, createdAt))
}
