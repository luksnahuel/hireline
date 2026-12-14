package hireline.testsupport

import hireline.core.chat.domain.conversations.Conversation
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Roles

class ScenarioBuilder(private val repositories: ChatRepositories) {
    fun conversation(configure: ConversationBuilder.() -> Unit = {}): Conversation =
        ConversationBuilder(
                persist = repositories.conversations::add,
                persistMessage = repositories.messages::add,
            )
            .apply(configure)
            .build()

    fun message(
        conversationId: ConversationId,
        configure: MessageBuilder.() -> Unit = {},
    ): Message =
        MessageBuilder(conversationId, persist = repositories.messages::add)
            .apply(configure)
            .build()

    fun userMessage(
        conversationId: ConversationId,
        text: String = MessageExamples.HIRING_BRIEF,
        configure: MessageBuilder.() -> Unit = {},
    ): Message =
        message(conversationId) {
            role = Roles.User
            this.text = text
            configure()
        }

    fun assistantMessage(
        conversationId: ConversationId,
        text: String = MessageExamples.ASSISTANT_CLARIFICATION,
        configure: MessageBuilder.() -> Unit = {},
    ): Message =
        message(conversationId) {
            role = Roles.Assistant
            this.text = text
            configure()
        }
}
