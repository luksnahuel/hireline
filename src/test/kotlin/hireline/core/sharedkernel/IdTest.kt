package hireline.core.sharedkernel

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.MessageId
import hireline.platform.time.Clock
import java.time.Instant
import java.util.UUID
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class IdTest {
    @Test
    fun `generating an id produces a version 7 UUID using the stopped clock`() {
        val earlier = Instant.parse("2026-03-10T09:00:00Z")
        val later = Instant.parse("2026-03-10T09:05:00Z")

        Clock.stoppedAt(earlier)
        val first = ConversationId()
        Clock.stoppedAt(later)
        val second = ConversationId()

        assertEquals(7, first.value.version())
        assertEquals(7, second.value.version())
        assertTrue(first.toString() < second.toString())
    }

    @Test
    fun `parsing a valid UUID string preserves its value`() {
        val raw = "01957f8a-6c40-7000-8000-000000000001"

        val id = ConversationId(raw)

        assertEquals(UUID.fromString(raw), id.value)
        assertEquals(raw, id.toString())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("malformedIds")
    fun `parsing a malformed id throws InvalidIdError`(raw: String) {
        assertThrows<InvalidIdError> { ConversationId(raw) }
    }

    @Test
    fun `ids are equal only when both their concrete type and UUID match`() {
        val uuid = UUID.fromString("01957f8a-6c40-7000-8000-000000000001")

        val first = ConversationId(uuid)
        val sameTypeAndUuid = ConversationId(uuid)
        val differentUuid = ConversationId(UUID.fromString("01957f8a-6c40-7000-8000-000000000002"))
        val differentTypeSameUuid = MessageId(uuid)

        assertEquals(first, sameTypeAndUuid)
        assertEquals(first.hashCode(), sameTypeAndUuid.hashCode())
        assertNotEquals(first, differentUuid)
        assertNotEquals(first, differentTypeSameUuid)
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    companion object {
        @JvmStatic
        fun malformedIds() =
            listOf(
                Named.of("empty string", ""),
                Named.of("plain text", "not-a-uuid"),
                Named.of("truncated UUID", "01957f8a-6c40-7000"),
            )
    }
}
