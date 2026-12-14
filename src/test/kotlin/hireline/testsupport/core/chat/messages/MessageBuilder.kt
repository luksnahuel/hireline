package hireline.testsupport.core.chat.messages

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.MessageId
import hireline.core.chat.domain.messages.Roles
import hireline.testsupport.fixtures.PersistentBuilder
import hireline.testsupport.fixtures.RepositoryProvider
import hireline.testsupport.fixtures.ScenarioBuilder
import java.time.Instant

class MessageBuilder(
    private val conversationId: ConversationId = ConversationId(),
    repositories: RepositoryProvider? = null,
) : PersistentBuilder<Message>(repositories) {
    private var id: MessageId = MessageId()
    private var role: Roles = Roles.User
    private var text: String = MessageExamples.userPrompts.one()
    private var createdAt: Instant = MessageExamples.timestamps.one()

    fun id(value: MessageId) = apply { id = value }

    fun fromUser(text: String = MessageExamples.userPrompts.one()) = apply {
        role = Roles.User
        this.text = text
    }

    fun fromAssistant(text: String = MessageExamples.assistantReplies.one()) = apply {
        role = Roles.Assistant
        this.text = text
    }

    fun text(value: String) = apply { text = value }

    fun createdAt(value: Instant) = apply { createdAt = value }

    override fun doBuild(): Message =
        Message.from(Message.Snapshot(id, conversationId, role, text, createdAt))

    override fun doSave(value: Message) {
        repositories?.messages?.add(value)
    }
}

fun message(
    conversationId: ConversationId = ConversationId(),
    configure: MessageBuilder.() -> Unit = {},
): Message = MessageBuilder(conversationId).apply(configure).build()

fun ScenarioBuilder.message(
    conversationId: ConversationId,
    configure: MessageBuilder.() -> Unit = {},
): Message = MessageBuilder(conversationId, repositories).apply(configure).build()

fun ScenarioBuilder.userMessage(
    conversationId: ConversationId,
    text: String = MessageExamples.userPrompts.one(),
    configure: MessageBuilder.() -> Unit = {},
): Message =
    message(conversationId) {
        fromUser(text)
        configure()
    }

fun ScenarioBuilder.assistantMessage(
    conversationId: ConversationId,
    text: String = MessageExamples.assistantReplies.one(),
    configure: MessageBuilder.() -> Unit = {},
): Message =
    message(conversationId) {
        fromAssistant(text)
        configure()
    }
