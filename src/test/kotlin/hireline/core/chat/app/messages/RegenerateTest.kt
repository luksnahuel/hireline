package hireline.core.chat.app.messages

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.conversations.ConversationNotFoundError
import hireline.core.chat.domain.messages.NothingToRegenerateError
import hireline.core.chat.domain.messages.Roles
import hireline.core.sharedkernel.InvalidIdError
import hireline.platform.embeddings.EmbeddingsProviderError
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles
import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.LlmProviderError
import hireline.platform.time.Clock
import hireline.testsupport.core.chat.conversations.ConversationExamples
import hireline.testsupport.core.chat.conversations.conversation
import hireline.testsupport.core.chat.messages.FakePostingSearch
import hireline.testsupport.core.chat.messages.MessageExamples
import hireline.testsupport.core.chat.messages.assistantMessage
import hireline.testsupport.core.chat.messages.foundPosting
import hireline.testsupport.core.postings.postings.PostingExamples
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
                nothingMatched,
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
            listOf(nothingMatched, ChatMessage(ChatRoles.User, MessageExamples.TAGLINE_PROMPT)),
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

    @Test
    fun `regenerating searches the same user messages again and replaces the old answer`() {
        val conversation = scenario.conversation {
            userMessage(MessageExamples.ROLES_QUESTION)
            assistantMessage(MessageExamples.ASSISTANT_CLARIFICATION)
            userMessage(MessageExamples.COUNTRY_FOLLOW_UP)
        }
        scenario.assistantMessage(conversation.id, MessageExamples.ROLE_DESCRIPTION)
        postingSearch.willFind(foundPosting { url(PostingExamples.URL_PLATFORM) })
        chatClient.willAnswer("Try [1].")

        drain(handler.handle(Regenerate(conversation.id.toString())))

        assertEquals(
            listOf(
                "${MessageExamples.ROLES_QUESTION}\n${MessageExamples.COUNTRY_FOLLOW_UP}",
            ),
            postingSearch.questions,
        )
        assertEquals(
            listOf(
                MessageExamples.ROLES_QUESTION,
                MessageExamples.ASSISTANT_CLARIFICATION,
                MessageExamples.COUNTRY_FOLLOW_UP,
                "Try [Senior Kotlin Engineer — Acme Payments](${PostingExamples.URL_PLATFORM}).",
            ),
            repositories.messages.historyOf(conversation.id).map { it.text },
        )
    }

    @Test
    fun `when the posting search fails during regeneration the previous answer stays intact`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.ROLES_QUESTION) }
        val previousAnswer =
            scenario.assistantMessage(conversation.id, MessageExamples.ROLE_DESCRIPTION)
        postingSearch.willFail(EmbeddingsProviderError.answered(503, "service unavailable"))

        assertThrows<EmbeddingsProviderError> {
            handler.handle(Regenerate(conversation.id.toString()))
        }

        assertEquals(
            previousAnswer.snapshot(),
            repositories.messages.historyOf(conversation.id).last().snapshot(),
        )
    }

    @BeforeEach
    fun stopClock() {
        Clock.stoppedAt(ConversationExamples.DEFAULT_CREATED_AT)
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    private fun drain(stream: AnswerStream): List<String> = stream.use {
        generateSequence { it.nextToken() }.toList()
    }

    private val repositories: RepositoryProvider = MemoryRepositoryProvider()
    private val scenario = ScenarioBuilder(repositories)
    private val chatClient = FakeChatClient()
    private val postingSearch = FakePostingSearch()
    private val handler =
        Regenerate.Handler(
            repositories.conversations,
            repositories.messages,
            GroundedAnswers(postingSearch, chatClient),
        )
    private val nothingMatched = NumberedPostings(emptyList()).instructions()
}
