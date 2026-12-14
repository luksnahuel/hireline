package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.core.chat.domain.conversations.Conversations
import hireline.testsupport.ConversationBuilder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

abstract class ConversationsContractTest {
    @Test
    fun `finding an added conversation returns an equal conversation with the same snapshot`() {
        val conversation = ConversationBuilder().build()
        conversations().add(conversation)

        val found = conversations().findBy(conversation.id)

        assertEquals(conversation.snapshot(), found?.snapshot())
    }

    @Test
    fun `finding a conversation that does not exist returns null`() {
        val found = conversations().findBy(ConversationId())

        assertNull(found)
    }

    @Test
    fun `getting an existing conversation returns it`() {
        val conversation = ConversationBuilder().build()
        conversations().add(conversation)

        val found = conversations().get(conversation.id)

        assertEquals(conversation.snapshot(), found.snapshot())
    }

    @Test
    fun `getting a missing conversation throws ConversationNotFoundError`() {
        val missingId = ConversationId()

        assertThrows<ConversationNotFoundError> { conversations().get(missingId) }
    }

    @Test
    fun `reading a conversation reconstructs a fresh instance from its stored snapshot`() {
        val conversation = ConversationBuilder().build()
        conversations().add(conversation)

        val firstRead = conversations().findBy(conversation.id)
        val secondRead = conversations().findBy(conversation.id)

        assertNotSame(conversation, firstRead)
        assertNotSame(firstRead, secondRead)
    }

    protected abstract fun conversations(): Conversations
}
