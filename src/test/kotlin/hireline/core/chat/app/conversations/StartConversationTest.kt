package hireline.core.chat.app.conversations

import hireline.core.chat.domain.conversations.ConversationId
import hireline.platform.time.Clock
import hireline.testsupport.core.chat.conversations.ConversationExamples
import hireline.testsupport.fixtures.MemoryRepositoryProvider
import hireline.testsupport.fixtures.RepositoryProvider
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class StartConversationTest {
    @Test
    fun `starting a conversation stores it and returns its id`() {
        val created = handler.handle(StartConversation)

        val stored = repositories.conversations.findBy(ConversationId(created.id))
        assertNotNull(stored)
        assertEquals(ConversationExamples.DEFAULT_CREATED_AT, stored?.createdAt)
    }

    @Test
    fun `starting a conversation initializes it with no messages`() {
        val created = handler.handle(StartConversation)

        val history = repositories.messages.historyOf(ConversationId(created.id))
        assertEquals(emptyList<Any>(), history)
    }

    @BeforeEach
    fun stopClock() {
        Clock.stoppedAt(ConversationExamples.DEFAULT_CREATED_AT)
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    private val repositories: RepositoryProvider = MemoryRepositoryProvider()
    private val handler = StartConversation.Handler(repositories.conversations)
}
