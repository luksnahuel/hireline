package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.MessageId
import hireline.core.chat.domain.messages.Messages
import hireline.core.chat.domain.messages.Roles
import hireline.testsupport.ConversationBuilder
import hireline.testsupport.DbTestExtension
import hireline.testsupport.MessageBuilder
import hireline.testsupport.MessageExamples
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.RegisterExtension

@Tag("slow")
class JooqMessagesTest : MessagesContractTest() {
    @Test
    fun `adding a message to a missing conversation throws ConversationNotFoundError`() {
        val missingConversationId = ConversationId()
        val message = MessageBuilder(missingConversationId).build()

        assertThrows<ConversationNotFoundError> { messages().add(message) }
    }

    @Test
    fun `replacing a message in a missing conversation throws ConversationNotFoundError`() {
        val missingConversationId = ConversationId()
        val replacement = MessageBuilder(missingConversationId).build()

        assertThrows<ConversationNotFoundError> { messages().replace(MessageId(), replacement) }
    }

    @Test
    fun `messages with identical timestamps preserve database identity sequence order`() {
        val conversation = ConversationBuilder().build().also(conversations()::add)
        val sameInstant = Instant.parse("2026-03-10T09:00:00Z")
        val first =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.User
                    text = MessageExamples.HIRING_BRIEF
                    createdAt = sameInstant
                }
                .build()
        val second =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.User
                    text = MessageExamples.FOLLOW_UP_STACK
                    createdAt = sameInstant
                }
                .build()
        val third =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.Assistant
                    text = MessageExamples.ROLE_DESCRIPTION
                    createdAt = sameInstant
                }
                .build()

        messages().add(first)
        messages().add(second)
        messages().add(third)

        assertEquals(
            listOf(first.id, second.id, third.id),
            messages().historyOf(conversation.id).map { it.id },
        )
    }

    override fun conversations(): Conversations = db.repositories.conversations

    override fun messages(): Messages = db.repositories.messages

    @JvmField @RegisterExtension val db = DbTestExtension()
}
