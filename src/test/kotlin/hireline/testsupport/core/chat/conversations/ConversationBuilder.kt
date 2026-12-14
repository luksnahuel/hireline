package hireline.testsupport.core.chat.conversations

import hireline.core.chat.domain.conversations.Conversation
import hireline.core.chat.domain.conversations.ConversationId
import hireline.testsupport.core.chat.messages.MessageBuilder
import hireline.testsupport.core.chat.messages.MessageExamples
import hireline.testsupport.fixtures.PersistentBuilder
import hireline.testsupport.fixtures.RepositoryProvider
import hireline.testsupport.fixtures.ScenarioBuilder
import java.time.Instant

class ConversationBuilder(repositories: RepositoryProvider? = null) :
    PersistentBuilder<Conversation>(repositories) {
    private var id: ConversationId = ConversationId()
    private var createdAt: Instant = ConversationExamples.timestamps.one()

    fun id(value: ConversationId) = apply { id = value }

    fun createdAt(value: Instant) = apply { createdAt = value }

    fun message(configure: MessageBuilder.() -> Unit = {}) = apply {
        child({ conversation -> MessageBuilder(conversation.id, repositories) }, configure)
    }

    fun userMessage(
        text: String = MessageExamples.userPrompts.one(),
        configure: MessageBuilder.() -> Unit = {},
    ) = apply {
        message {
            fromUser(text)
            configure()
        }
    }

    fun assistantMessage(
        text: String = MessageExamples.assistantReplies.one(),
        configure: MessageBuilder.() -> Unit = {},
    ) = apply {
        message {
            fromAssistant(text)
            configure()
        }
    }

    override fun doBuild(): Conversation = Conversation.from(Conversation.Snapshot(id, createdAt))

    override fun doSave(value: Conversation) {
        repositories?.conversations?.add(value)
    }
}

fun conversation(configure: ConversationBuilder.() -> Unit = {}): Conversation =
    ConversationBuilder().apply(configure).build()

fun ScenarioBuilder.conversation(configure: ConversationBuilder.() -> Unit = {}): Conversation =
    ConversationBuilder(repositories).apply(configure).build()
