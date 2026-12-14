package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.MessageId
import hireline.core.chat.domain.messages.Messages
import hireline.testsupport.core.chat.conversations.conversation
import hireline.testsupport.core.chat.messages.MessageExamples
import hireline.testsupport.core.chat.messages.message
import hireline.testsupport.testing.DbTestExtension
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
        val message = message(missingConversationId)

        assertThrows<ConversationNotFoundError> { messages().add(message) }
    }

    @Test
    fun `replacing a message in a missing conversation throws ConversationNotFoundError`() {
        val missingConversationId = ConversationId()
        val replacement = message(missingConversationId)

        assertThrows<ConversationNotFoundError> { messages().replace(MessageId(), replacement) }
    }

    @Test
    fun `messages with identical timestamps preserve database identity sequence order`() {
        val conversation = conversation().also(conversations()::add)
        val sameInstant = Instant.parse("2026-03-10T09:00:00Z")
        val first =
            message(conversation.id) {
                fromUser(MessageExamples.HIRING_BRIEF)
                createdAt(sameInstant)
            }
        val second =
            message(conversation.id) {
                fromUser(MessageExamples.FOLLOW_UP_STACK)
                createdAt(sameInstant)
            }
        val third =
            message(conversation.id) {
                fromAssistant(MessageExamples.ROLE_DESCRIPTION)
                createdAt(sameInstant)
            }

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
