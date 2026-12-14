package hireline.core.chat.app.messages

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.core.chat.domain.messages.NothingToRegenerateError
import hireline.core.chat.domain.messages.Roles
import hireline.core.sharedkernel.InvalidIdError
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles
import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.LlmProviderError
import hireline.platform.time.Clock
import hireline.testsupport.core.chat.conversations.ConversationExamples
import hireline.testsupport.core.chat.conversations.conversation
import hireline.testsupport.core.chat.messages.MessageExamples
import hireline.testsupport.core.chat.messages.assistantMessage
import hireline.testsupport.fixtures.MemoryRepositoryProvider
import hireline.testsupport.fixtures.RepositoryProvider
import hireline.testsupport.fixtures.ScenarioBuilder
import hireline.testsupport.platform.llm.FakeChatClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class RegenerateTest {
    @Test
    fun `regenerating after an assistant answer omits it from the prompt and replaces it with a new id`() {
        val conversation = scenario.conversation {
            userMessage(MessageExamples.HIRING_BRIEF)
            assistantMessage(MessageExamples.ASSISTANT_CLARIFICATION)
            userMessage(MessageExamples.TAGLINE_PROMPT)
        }
        val previousAnswer =
            scenario.assistantMessage(conversation.id, MessageExamples.INITIAL_TAGLINE)
        chatClient.willAnswer("Better engineering hires, ", "less noise.")

        val stream = handler.handle(Regenerate(conversation.id.toString()))
        val tokens = drain(stream)

        assertEquals(
            listOf(
                ChatMessage(ChatRoles.User, MessageExamples.HIRING_BRIEF),
                ChatMessage(ChatRoles.Assistant, MessageExamples.ASSISTANT_CLARIFICATION),
                ChatMessage(ChatRoles.User, MessageExamples.TAGLINE_PROMPT),
            ),
            chatClient.lastPrompt,
        )
        assertEquals(listOf("Better engineering hires, ", "less noise."), tokens)
        val history = repositories.messages.historyOf(conversation.id)
        assertEquals(history.last().id.toString(), stream.messageId)
        assertNotEquals(previousAnswer.id.toString(), stream.messageId)
        assertEquals(
            listOf(
                Roles.User to MessageExamples.HIRING_BRIEF,
                Roles.Assistant to MessageExamples.ASSISTANT_CLARIFICATION,
                Roles.User to MessageExamples.TAGLINE_PROMPT,
                Roles.Assistant to MessageExamples.REVISED_TAGLINE,
            ),
            history.map { it.role to it.text },
        )
    }

    @Test
    fun `regenerating after an unanswered user message generates and appends the assistant answer`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.TAGLINE_PROMPT) }
        chatClient.willAnswer(MessageExamples.REVISED_TAGLINE)

        val stream = handler.handle(Regenerate(conversation.id.toString()))
        val tokens = drain(stream)

        assertEquals(
            listOf(ChatMessage(ChatRoles.User, MessageExamples.TAGLINE_PROMPT)),
            chatClient.lastPrompt,
        )
        assertEquals(listOf(MessageExamples.REVISED_TAGLINE), tokens)
        val history = repositories.messages.historyOf(conversation.id)
        assertEquals(history.last().id.toString(), stream.messageId)
        assertEquals(
            listOf(
                Roles.User to MessageExamples.TAGLINE_PROMPT,
                Roles.Assistant to MessageExamples.REVISED_TAGLINE,
            ),
            history.map { it.role to it.text },
        )
    }

    @Test
    fun `regenerating an empty conversation throws NothingToRegenerateError without calling the LLM`() {
        val conversation = scenario.conversation()

        assertThrows<NothingToRegenerateError> {
            handler.handle(Regenerate(conversation.id.toString()))
        }

        assertEquals(emptyList<List<ChatMessage>>(), chatClient.prompts)
    }

    @Test
    fun `regenerating a missing conversation throws ConversationNotFoundError without calling the LLM`() {
        val missingId = ConversationId()

        assertThrows<ConversationNotFoundError> { handler.handle(Regenerate(missingId.toString())) }

        assertEquals(emptyList<List<ChatMessage>>(), chatClient.prompts)
    }

    @Test
    fun `regenerating a malformed conversation id throws InvalidIdError without calling the LLM`() {
        assertThrows<InvalidIdError> { handler.handle(Regenerate("not-a-uuid")) }

        assertEquals(emptyList<List<ChatMessage>>(), chatClient.prompts)
    }

    @Test
    fun `when the LLM fails before the first token during regeneration the previous answer stays intact`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.TAGLINE_PROMPT) }
        val previousAnswer =
            scenario.assistantMessage(conversation.id, MessageExamples.INITIAL_TAGLINE)
        chatClient.willFail(LlmProviderError(503, "service unavailable"))

        assertThrows<LlmProviderError> { handler.handle(Regenerate(conversation.id.toString())) }

        assertEquals(
            previousAnswer.snapshot(),
            repositories.messages.historyOf(conversation.id).last().snapshot(),
        )
    }

    @Test
    fun `when the LLM drops the stream mid-regeneration the previous answer stays intact`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.TAGLINE_PROMPT) }
        val previousAnswer =
            scenario.assistantMessage(conversation.id, MessageExamples.INITIAL_TAGLINE)
        chatClient.willFailMidStream("Better engineering hires")

        val stream = handler.handle(Regenerate(conversation.id.toString()))
        val firstToken = stream.nextToken()
        assertThrows<LlmIncompleteAnswerError> { stream.nextToken() }

        assertEquals("Better engineering hires", firstToken)
        assertEquals(
            previousAnswer.snapshot(),
            repositories.messages.historyOf(conversation.id).last().snapshot(),
        )
    }

    @Test
    fun `closing the answer stream mid-regeneration closes the LLM stream and keeps the previous answer`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.TAGLINE_PROMPT) }
        val previousAnswer =
            scenario.assistantMessage(conversation.id, MessageExamples.INITIAL_TAGLINE)
        chatClient.willAnswer("Better engineering hires, ", "less noise.")

        val firstToken =
            handler.handle(Regenerate(conversation.id.toString())).use { stream ->
                stream.nextToken()
            }

        assertEquals("Better engineering hires, ", firstToken)
        assertTrue(chatClient.lastStreamClosed)
        assertEquals(
            previousAnswer.snapshot(),
            repositories.messages.historyOf(conversation.id).last().snapshot(),
        )
    }

    @BeforeEach
    fun setUp() {
        Clock.stoppedAt(ConversationExamples.DEFAULT_CREATED_AT)
        repositories = MemoryRepositoryProvider()
        scenario = ScenarioBuilder(repositories)
        chatClient = FakeChatClient()
        handler = Regenerate.Handler(repositories.conversations, repositories.messages, chatClient)
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    private fun drain(stream: AnswerStream): List<String> = stream.use {
        generateSequence { it.nextToken() }.toList()
    }

    private lateinit var repositories: RepositoryProvider
    private lateinit var scenario: ScenarioBuilder
    private lateinit var chatClient: FakeChatClient
    private lateinit var handler: Regenerate.Handler
}
