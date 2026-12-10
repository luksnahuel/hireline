package hireline.core.chat.domain.conversations

import hireline.core.sharedkernel.InvalidIdError
import hireline.platform.time.Clock
import java.time.Instant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ConversationTest {
    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    @Test
    fun `conversations are equal when they share the same id`() {
        val id = ConversationId()
        val first = Conversation.from(Conversation.Snapshot(id, Instant.EPOCH))
        val sameId = Conversation.from(Conversation.Snapshot(id, Instant.EPOCH.plusSeconds(1)))
        val differentId = Conversation.from(Conversation.Snapshot(ConversationId(), Instant.EPOCH))

        assertEquals(first, sameId)
        assertEquals(first.hashCode(), sameId.hashCode())
        assertNotEquals(first, differentId)
    }

    @Test
    fun `starting a conversation uses the stopped clock`() {
        val instant = Instant.parse("2026-01-15T10:00:00Z")
        Clock.stoppedAt(instant)

        val conversation = Conversation.start()

        assertEquals(instant, conversation.createdAt)
    }

    @Test
    fun `a malformed conversation id is rejected`() {
        assertThrows<InvalidIdError> { ConversationId("not-a-uuid") }
    }
}
