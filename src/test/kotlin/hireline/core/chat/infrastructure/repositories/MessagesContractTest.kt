package hireline.core.chat.infrastructure.repositories

import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Messages
import hireline.core.chat.domain.messages.Roles
import hireline.testsupport.ConversationBuilder
import hireline.testsupport.MessageBuilder
import hireline.testsupport.MessageExamples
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
        val firstPrompt =
            MessageBuilder(firstConversation.id)
                .apply {
                    role = Roles.User
                    text = MessageExamples.HIRING_BRIEF
                }
                .build()
        val firstReply =
            MessageBuilder(firstConversation.id)
                .apply {
                    role = Roles.Assistant
                    text = MessageExamples.ASSISTANT_CLARIFICATION
                }
                .build()
        val otherPrompt =
            MessageBuilder(otherConversation.id)
                .apply {
                    role = Roles.User
                    text = MessageExamples.TAGLINE_PROMPT
                }
                .build()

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
        val opening =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.User
                    text = MessageExamples.HIRING_BRIEF
                }
                .build()
        val openingReply =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.Assistant
                    text = MessageExamples.ASSISTANT_CLARIFICATION
                }
                .build()
        val taglinePrompt =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.User
                    text = MessageExamples.TAGLINE_PROMPT
                }
                .build()
        val initialAnswer =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.Assistant
                    text = MessageExamples.INITIAL_TAGLINE
                }
                .build()
        val revisedAnswer =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.Assistant
                    text = MessageExamples.REVISED_TAGLINE
                }
                .build()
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
            MessageBuilder(otherConversation.id)
                .apply {
                    role = Roles.Assistant
                    text = MessageExamples.INITIAL_TAGLINE
                }
                .build()
        val replacement =
            MessageBuilder(conversation.id)
                .apply {
                    role = Roles.Assistant
                    text = MessageExamples.REVISED_TAGLINE
                }
                .build()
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
        val message = MessageBuilder(conversation.id).build()
        messages().add(message)

        val firstRead = messages().historyOf(conversation.id).single()
        val secondRead = messages().historyOf(conversation.id).single()

        assertNotSame(message, firstRead)
        assertNotSame(firstRead, secondRead)
    }

    protected abstract fun conversations(): Conversations

    protected abstract fun messages(): Messages

    private fun addConversation() = ConversationBuilder().build().also(conversations()::add)
}
