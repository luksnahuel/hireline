package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Messages
import hireline.testsupport.core.chat.conversations.conversation
import hireline.testsupport.core.chat.messages.MessageExamples
import hireline.testsupport.core.chat.messages.message
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Test

abstract class MessagesContractTest {
    @Test
    fun `history of a conversation with no messages is empty`() {
        val conversation = addConversation()

        val history = messages().historyOf(conversation.id)

        assertEquals(emptyList<Message>(), history)
    }

    @Test
    fun `messages are returned in insertion order and isolated per conversation`() {
        val firstConversation = addConversation()
        val otherConversation = addConversation()
        val firstPrompt = message(firstConversation.id) { fromUser(MessageExamples.HIRING_BRIEF) }
        val firstReply =
            message(firstConversation.id) { fromAssistant(MessageExamples.ASSISTANT_CLARIFICATION) }
        val otherPrompt = message(otherConversation.id) { fromUser(MessageExamples.TAGLINE_PROMPT) }

        messages().add(firstPrompt)
        messages().add(otherPrompt)
        messages().add(firstReply)

        assertEquals(
            listOf(firstPrompt.snapshot(), firstReply.snapshot()),
            messages().historyOf(firstConversation.id).map(Message::snapshot),
        )
        assertEquals(
            listOf(otherPrompt.snapshot()),
            messages().historyOf(otherConversation.id).map(Message::snapshot),
        )
    }

    @Test
    fun `replacing the trailing message swaps it while preserving prior history order`() {
        val conversation = addConversation()
        val opening = message(conversation.id) { fromUser(MessageExamples.HIRING_BRIEF) }
        val openingReply =
            message(conversation.id) { fromAssistant(MessageExamples.ASSISTANT_CLARIFICATION) }
        val taglinePrompt = message(conversation.id) { fromUser(MessageExamples.TAGLINE_PROMPT) }
        val initialAnswer =
            message(conversation.id) { fromAssistant(MessageExamples.INITIAL_TAGLINE) }
        val revisedAnswer =
            message(conversation.id) { fromAssistant(MessageExamples.REVISED_TAGLINE) }
        messages().add(opening)
        messages().add(openingReply)
        messages().add(taglinePrompt)
        messages().add(initialAnswer)

        messages().replace(initialAnswer.id, revisedAnswer)

        assertEquals(
            listOf(
                opening.snapshot(),
                openingReply.snapshot(),
                taglinePrompt.snapshot(),
                revisedAnswer.snapshot(),
            ),
            messages().historyOf(conversation.id).map(Message::snapshot),
        )
    }

    @Test
    fun `replacing a message does not delete a message belonging to another conversation`() {
        val conversation = addConversation()
        val otherConversation = addConversation()
        val otherMessage =
            message(otherConversation.id) { fromAssistant(MessageExamples.INITIAL_TAGLINE) }
        val replacement =
            message(conversation.id) { fromAssistant(MessageExamples.REVISED_TAGLINE) }
        messages().add(otherMessage)

        messages().replace(otherMessage.id, replacement)

        assertEquals(
            listOf(otherMessage.snapshot()),
            messages().historyOf(otherConversation.id).map(Message::snapshot),
        )
        assertEquals(
            listOf(replacement.snapshot()),
            messages().historyOf(conversation.id).map(Message::snapshot),
        )
    }

    @Test
    fun `reading message history reconstructs fresh instances from stored snapshots`() {
        val conversation = addConversation()
        val message = message(conversation.id)
        messages().add(message)

        val firstRead = messages().historyOf(conversation.id).single()
        val secondRead = messages().historyOf(conversation.id).single()

        assertNotSame(message, firstRead)
        assertNotSame(firstRead, secondRead)
    }

    protected abstract fun conversations(): Conversations

    protected abstract fun messages(): Messages

    private fun addConversation() = conversation().also(conversations()::add)
}
