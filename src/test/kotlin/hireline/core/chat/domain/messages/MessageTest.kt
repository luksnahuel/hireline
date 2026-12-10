package hireline.core.chat.domain.messages

import hireline.core.chat.domain.conversations.ConversationId
import java.time.Instant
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
    fun `a message from the user can't be blank`(text: String) {
        val conversationId = ConversationId()

        assertThrows<EmptyMessageError> { Message.fromUser(conversationId, text) }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("blankTexts")
    fun `a message from the assistant can't be blank`(text: String) {
        val conversationId = ConversationId()

        assertThrows<EmptyMessageError> { Message.fromAssistant(conversationId, text) }
    }

    @Test
    fun `messages are equal when they share the same id`() {
        val id = MessageId()
        val conversationId = ConversationId()
        val first =
            Message.from(
                Message.Snapshot(id, conversationId, Roles.User, "Hi", Instant.EPOCH),
            )
        val sameId =
            Message.from(
                Message.Snapshot(
                    id,
                    conversationId,
                    Roles.Assistant,
                    "Different text",
                    Instant.EPOCH.plusSeconds(1),
                ),
            )
        val differentId =
            Message.from(
                Message.Snapshot(MessageId(), conversationId, Roles.User, "Hi", Instant.EPOCH),
            )

        assertEquals(first, sameId)
        assertEquals(first.hashCode(), sameId.hashCode())
        assertNotEquals(first, differentId)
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
