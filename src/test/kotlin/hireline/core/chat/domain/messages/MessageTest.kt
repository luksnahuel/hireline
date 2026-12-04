package hireline.core.chat.domain.messages

import hireline.core.chat.domain.conversations.ConversationId
import java.time.Clock
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class MessageTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("blankTexts")
    fun `a message from the user can't be blank`(text: String) {
        val conversationId = ConversationId.generate()

        assertThrows<BlankMessageError> {
            Message.fromUser(conversationId, text, Clock.systemUTC())
        }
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
