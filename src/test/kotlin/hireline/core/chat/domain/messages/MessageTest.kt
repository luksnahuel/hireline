package hireline.core.chat.domain.messages

import hireline.core.chat.domain.conversations.ConversationId
import hireline.platform.time.Clock
import hireline.testsupport.core.chat.messages.MessageExamples
import java.time.Instant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class MessageTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("blankTexts")
    fun `a message from the user cannot be blank`(text: String) {
        val conversationId = ConversationId()

        assertThrows<EmptyMessageError> { Message.fromUser(conversationId, text) }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("blankTexts")
    fun `a message from the assistant cannot be blank`(text: String) {
        val conversationId = ConversationId()

        assertThrows<EmptyMessageError> { Message.fromAssistant(conversationId, text) }
    }

    @Test
    fun `creating user and assistant messages captures their role, text, and stopped clock`() {
        val conversationId = ConversationId()
        val instant = Instant.parse("2026-03-10T09:01:00Z")
        Clock.stoppedAt(instant)

        val userMessage = Message.fromUser(conversationId, MessageExamples.HIRING_BRIEF)
        val assistantMessage =
            Message.fromAssistant(conversationId, MessageExamples.ASSISTANT_CLARIFICATION)

        assertEquals(Roles.User, userMessage.role)
        assertEquals(MessageExamples.HIRING_BRIEF, userMessage.text)
        assertEquals(instant, userMessage.createdAt)
        assertEquals(Roles.Assistant, assistantMessage.role)
        assertEquals(MessageExamples.ASSISTANT_CLARIFICATION, assistantMessage.text)
        assertEquals(instant, assistantMessage.createdAt)
    }

    @Test
    fun `messages are equal when they share the same id`() {
        val id = MessageId()
        val conversationId = ConversationId()
        val first =
            Message.from(
                Message.Snapshot(
                    id,
                    conversationId,
                    Roles.User,
                    MessageExamples.HIRING_BRIEF,
                    Instant.EPOCH,
                ),
            )
        val sameId =
            Message.from(
                Message.Snapshot(
                    id,
                    conversationId,
                    Roles.Assistant,
                    MessageExamples.ASSISTANT_CLARIFICATION,
                    Instant.EPOCH.plusSeconds(1),
                ),
            )
        val differentId =
            Message.from(
                Message.Snapshot(
                    MessageId(),
                    conversationId,
                    Roles.User,
                    MessageExamples.HIRING_BRIEF,
                    Instant.EPOCH,
                ),
            )

        assertEquals(first, sameId)
        assertEquals(first.hashCode(), sameId.hashCode())
        assertNotEquals(first, differentId)
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    companion object {
        @JvmStatic
        fun blankTexts() =
            listOf(
                Named.of("empty", ""),
                Named.of("only spaces", "   "),
                Named.of("only a newline and a tab", "\n\t"),
            )
    }
}
