package hireline.core.chat.infrastructure.queries

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.models.ConversationDto
import hireline.core.chat.app.conversations.models.MessageDto
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.core.sharedkernel.InvalidIdError
import hireline.testsupport.core.chat.conversations.conversation
import hireline.testsupport.core.chat.messages.MessageExamples
import hireline.testsupport.core.chat.messages.assistantMessage
import hireline.testsupport.core.chat.messages.userMessage
import hireline.testsupport.testing.DbTest
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class GetConversationHandlerTest : DbTest() {
    @Test
    fun `reading an empty conversation returns its id with no messages`() {
        val conversation = scenario.conversation()

        val result = handler().handle(GetConversation(conversation.id.toString()))

        assertEquals(ConversationDto(conversation.id.toString(), emptyList()), result)
    }

    @Test
    fun `reading a conversation returns its messages in order with exact DTO fields`() {
        val conversation = scenario.conversation()
        val firstTimestamp = Instant.parse("2026-03-10T09:01:00Z")
        val secondTimestamp = Instant.parse("2026-03-10T09:02:00Z")
        val thirdTimestamp = Instant.parse("2026-03-10T09:03:00Z")
        val first =
            scenario.userMessage(conversation.id, MessageExamples.HIRING_BRIEF) {
                createdAt(firstTimestamp)
            }
        val second =
            scenario.assistantMessage(conversation.id, MessageExamples.ASSISTANT_CLARIFICATION) {
                createdAt(secondTimestamp)
            }
        val third =
            scenario.userMessage(conversation.id, MessageExamples.FOLLOW_UP_STACK) {
                createdAt(thirdTimestamp)
            }

        val result = handler().handle(GetConversation(conversation.id.toString()))

        assertEquals(
            ConversationDto(
                id = conversation.id.toString(),
                messages =
                    listOf(
                        MessageDto(
                            first.id.toString(),
                            "user",
                            MessageExamples.HIRING_BRIEF,
                            firstTimestamp.toString(),
                        ),
                        MessageDto(
                            second.id.toString(),
                            "assistant",
                            MessageExamples.ASSISTANT_CLARIFICATION,
                            secondTimestamp.toString(),
                        ),
                        MessageDto(
                            third.id.toString(),
                            "user",
                            MessageExamples.FOLLOW_UP_STACK,
                            thirdTimestamp.toString(),
                        ),
                    ),
            ),
            result,
        )
    }

    @Test
    fun `reading a missing conversation throws ConversationNotFoundError`() {
        val missingId = ConversationId()

        assertThrows<ConversationNotFoundError> {
            handler().handle(GetConversation(missingId.toString()))
        }
    }

    @Test
    fun `reading a malformed conversation id throws InvalidIdError`() {
        assertThrows<InvalidIdError> { handler().handle(GetConversation("not-a-uuid")) }
    }

    private fun handler() = GetConversationHandler(dsl)
}
