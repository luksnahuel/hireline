package hireline.core.chat.app.messages

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.core.chat.domain.conversations.Conversation
import hireline.core.chat.domain.messages.EmptyMessageError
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
import hireline.testsupport.core.chat.messages.foundPosting
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.fixtures.MemoryRepositoryProvider
import hireline.testsupport.fixtures.RepositoryProvider
import hireline.testsupport.fixtures.ScenarioBuilder
import hireline.testsupport.platform.llm.FakeChatClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class SendMessageTest {
    @Test
    fun `sending a message streams tokens and stores user and assistant messages in order`() {
        val conversation = scenario.conversation()
        chatClient.willAnswer("Better engineering hires, ", "less noise.")

        val stream =
            handler.handle(SendMessage(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT))
        val tokens = drain(stream)

        assertEquals(listOf("Better engineering hires, ", "less noise."), tokens)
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
    fun `sending a follow-up message sends the full conversation history to the LLM in order`() {
        val conversation = scenario.conversation {
            userMessage(MessageExamples.HIRING_BRIEF)
            assistantMessage(MessageExamples.ASSISTANT_CLARIFICATION)
        }
        chatClient.willAnswer(MessageExamples.ROLE_DESCRIPTION)

        drain(
            handler.handle(
                SendMessage(conversation.id.toString(), MessageExamples.FOLLOW_UP_STACK),
            ),
        )

        assertEquals(
            listOf(
                nothingMatched,
                ChatMessage(ChatRoles.User, MessageExamples.HIRING_BRIEF),
                ChatMessage(ChatRoles.Assistant, MessageExamples.ASSISTANT_CLARIFICATION),
                ChatMessage(ChatRoles.User, MessageExamples.FOLLOW_UP_STACK),
            ),
            chatClient.lastPrompt,
        )
    }

    @Test
    fun `sending a second user message after an unanswered turn sends both user messages and stores one answer`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.HIRING_BRIEF) }
        chatClient.willAnswer(MessageExamples.ROLE_DESCRIPTION)

        val tokens =
            drain(
                handler.handle(
                    SendMessage(conversation.id.toString(), MessageExamples.FOLLOW_UP_STACK),
                ),
            )

        assertEquals(
            listOf(
                nothingMatched,
                ChatMessage(ChatRoles.User, MessageExamples.HIRING_BRIEF),
                ChatMessage(ChatRoles.User, MessageExamples.FOLLOW_UP_STACK),
            ),
            chatClient.lastPrompt,
        )
        assertEquals(listOf(MessageExamples.ROLE_DESCRIPTION), tokens)
        assertEquals(
            listOf(
                Roles.User to MessageExamples.HIRING_BRIEF,
                Roles.User to MessageExamples.FOLLOW_UP_STACK,
                Roles.Assistant to MessageExamples.ROLE_DESCRIPTION,
            ),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("blankTexts")
    fun `sending a blank message throws EmptyMessageError without storing or calling the LLM`(
        blankText: String,
    ) {
        val conversation = scenario.conversation()

        assertThrows<EmptyMessageError> {
            handler.handle(SendMessage(conversation.id.toString(), blankText))
        }

        assertEquals(emptyList<Any>(), repositories.messages.historyOf(conversation.id))
        assertEquals(emptyList<List<ChatMessage>>(), chatClient.prompts)
    }

    @Test
    fun `sending to a malformed conversation id throws InvalidIdError without calling the LLM`() {
        assertThrows<InvalidIdError> {
            handler.handle(SendMessage("not-a-uuid", MessageExamples.HIRING_BRIEF))
        }

        assertEquals(emptyList<List<ChatMessage>>(), chatClient.prompts)
    }

    @Test
    fun `when the LLM fails before the first token the user message stays saved`() {
        val conversation = scenario.conversation()
        chatClient.willFail(LlmProviderError(503, "service unavailable"))

        assertThrows<LlmProviderError> {
            handler.handle(SendMessage(conversation.id.toString(), MessageExamples.HIRING_BRIEF))
        }

        assertEquals(
            listOf(Roles.User to MessageExamples.HIRING_BRIEF),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @Test
    fun `when the LLM drops the stream mid-answer no partial assistant message is saved`() {
        val conversation = scenario.conversation()
        chatClient.willFailMidStream("Better engineering hires")

        val stream =
            handler.handle(SendMessage(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT))
        val firstToken = stream.nextToken()
        assertThrows<LlmIncompleteAnswerError> { stream.nextToken() }

        assertEquals("Better engineering hires", firstToken)
        assertEquals(
            listOf(Roles.User to MessageExamples.TAGLINE_PROMPT),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @Test
    fun `when the LLM completes with an empty answer no assistant message is saved`() {
        val conversation = scenario.conversation()
        chatClient.willFailMidStream(
            error = LlmIncompleteAnswerError("The LLM provider returned an empty answer"),
        )

        val stream =
            handler.handle(SendMessage(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT))
        assertThrows<LlmIncompleteAnswerError> { stream.nextToken() }

        assertEquals(
            listOf(Roles.User to MessageExamples.TAGLINE_PROMPT),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @Test
    fun `closing the answer stream mid-answer closes the LLM stream and saves no partial answer`() {
        val conversation = scenario.conversation()
        chatClient.willAnswer("Better engineering hires, ", "less noise.")

        val firstToken =
            handler
                .handle(SendMessage(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT))
                .use { stream -> stream.nextToken() }

        assertEquals("Better engineering hires, ", firstToken)
        assertTrue(chatClient.lastStreamClosed)
        assertEquals(
            listOf(Roles.User to MessageExamples.TAGLINE_PROMPT),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @Test
    fun `a cited posting reaches the reader and the stored answer as its link`() {
        val conversation = scenario.conversation()
        postingSearch.willFind(foundPosting())
        chatClient.willAnswer("Try [1].")

        val tokens = drain(send(conversation, MessageExamples.ROLES_QUESTION))

        assertEquals(listOf("Try $KOTLIN_LINK."), tokens)
        assertEquals("Try $KOTLIN_LINK.", storedTextsOf(conversation).last())
    }

    @Test
    fun `the model is given the found postings ahead of the history`() {
        val conversation = scenario.conversation()
        postingSearch.willFind(foundPosting())
        chatClient.willAnswer("Try [1].")

        drain(send(conversation, MessageExamples.ROLES_QUESTION))

        assertEquals(
            listOf(
                NumberedPostings(listOf(foundPosting())).instructions(),
                ChatMessage(ChatRoles.User, MessageExamples.ROLES_QUESTION),
            ),
            chatClient.lastPrompt,
        )
    }

    @Test
    fun `a follow-up question is searched together with the question before it`() {
        val conversation = scenario.conversation {
            userMessage(MessageExamples.ROLES_QUESTION)
            assistantMessage(MessageExamples.ASSISTANT_CLARIFICATION)
        }
        chatClient.willAnswer(MessageExamples.ROLE_DESCRIPTION)

        drain(send(conversation, MessageExamples.COUNTRY_FOLLOW_UP))

        assertEquals(
            "${MessageExamples.ROLES_QUESTION}\n${MessageExamples.COUNTRY_FOLLOW_UP}",
            postingSearch.lastQuestion,
        )
    }

    @Test
    fun `only the last three user messages are searched, oldest first`() {
        val conversation = scenario.conversation {
            userMessage(MessageExamples.HIRING_BRIEF)
            userMessage(MessageExamples.FOLLOW_UP_STACK)
            userMessage(MessageExamples.ROLES_QUESTION)
            assistantMessage(MessageExamples.ASSISTANT_CLARIFICATION)
            userMessage(MessageExamples.COUNTRY_FOLLOW_UP)
        }
        chatClient.willAnswer(MessageExamples.ROLE_DESCRIPTION)

        drain(send(conversation, MessageExamples.TAGLINE_PROMPT))

        assertEquals(
            listOf(
                    MessageExamples.ROLES_QUESTION,
                    MessageExamples.COUNTRY_FOLLOW_UP,
                    MessageExamples.TAGLINE_PROMPT,
                )
                .joinToString("\n"),
            postingSearch.lastQuestion,
        )
    }

    @Test
    fun `with nothing found the model is still called and told that nothing matched`() {
        val conversation = scenario.conversation()
        chatClient.willAnswer(MessageExamples.ASSISTANT_CLARIFICATION)

        val tokens = drain(send(conversation, MessageExamples.ROLES_QUESTION))

        assertEquals(listOf(MessageExamples.ASSISTANT_CLARIFICATION), tokens)
        val instructions = chatClient.lastPrompt.first()
        assertEquals(ChatRoles.System, instructions.role)
        assertTrue("No job postings matched" in instructions.content, instructions.content)
    }

    @Test
    fun `with nothing found bracketed numbers stay as the model wrote them`() {
        val conversation = scenario.conversation()
        chatClient.willAnswer("Read items[0]", " first.")

        val tokens = drain(send(conversation, MessageExamples.TAGLINE_PROMPT))

        assertEquals(listOf("Read items[0]", " first."), tokens)
        assertEquals("Read items[0] first.", storedTextsOf(conversation).last())
    }

    @Test
    fun `an answer with nothing left after its citations fails and can be regenerated`() {
        val conversation = scenario.conversation()
        postingSearch.willFind(foundPosting(), foundPosting(), foundPosting())
        chatClient.willAnswer("[7]")

        val stream = send(conversation, MessageExamples.ROLES_QUESTION)

        assertThrows<LlmIncompleteAnswerError> { drain(stream) }
        assertEquals(listOf(MessageExamples.ROLES_QUESTION), storedTextsOf(conversation))
        chatClient.willAnswer("Try [1].")
        drain(regenerate.handle(Regenerate(conversation.id.toString())))
        assertEquals(
            listOf(MessageExamples.ROLES_QUESTION, "Try $KOTLIN_LINK."),
            storedTextsOf(conversation),
        )
    }

    @Test
    fun `an answer with only whitespace left after its citations is not stored`() {
        val conversation = scenario.conversation()
        postingSearch.willFind(foundPosting())
        chatClient.willAnswer(" ", "[7]", "\n")

        val stream = send(conversation, MessageExamples.ROLES_QUESTION)

        assertThrows<LlmIncompleteAnswerError> { drain(stream) }
        assertEquals(listOf(MessageExamples.ROLES_QUESTION), storedTextsOf(conversation))
    }

    @Test
    fun `when the posting search fails the user message stays saved and no answer is stored`() {
        val conversation = scenario.conversation()
        postingSearch.willFail(EmbeddingsProviderError.answered(503, "service unavailable"))

        assertThrows<EmbeddingsProviderError> {
            send(conversation, MessageExamples.ROLES_QUESTION)
        }

        assertEquals(listOf(MessageExamples.ROLES_QUESTION), storedTextsOf(conversation))
        assertEquals(emptyList<List<ChatMessage>>(), chatClient.prompts)
    }

    @Test
    fun `closing an answer built from postings closes the LLM stream`() {
        val conversation = scenario.conversation()
        postingSearch.willFind(foundPosting())
        chatClient.willAnswer("Try ", "[1].")

        send(conversation, MessageExamples.ROLES_QUESTION).use { stream -> stream.nextToken() }

        assertTrue(chatClient.lastStreamClosed)
        assertEquals(listOf(MessageExamples.ROLES_QUESTION), storedTextsOf(conversation))
    }

    @BeforeEach
    fun stopClock() {
        Clock.stoppedAt(ConversationExamples.DEFAULT_CREATED_AT)
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    private fun send(conversation: Conversation, text: String): AnswerStream =
        handler.handle(SendMessage(conversation.id.toString(), text))

    private fun drain(stream: AnswerStream): List<String> = stream.use {
        generateSequence { it.nextToken() }.toList()
    }

    private fun storedTextsOf(conversation: Conversation): List<String> =
        repositories.messages.historyOf(conversation.id).map { it.text }

    private val repositories: RepositoryProvider = MemoryRepositoryProvider()
    private val scenario = ScenarioBuilder(repositories)
    private val chatClient = FakeChatClient()
    private val postingSearch = FakePostingSearch()
    private val groundedAnswers = GroundedAnswers(postingSearch, chatClient)
    private val handler = SendMessage.Handler(repositories.messages, groundedAnswers)
    private val regenerate =
        Regenerate.Handler(repositories.conversations, repositories.messages, groundedAnswers)
    private val nothingMatched = NumberedPostings(emptyList()).instructions()

    companion object {
        private const val KOTLIN_LINK =
            "[Senior Kotlin Engineer — Acme Payments](${PostingExamples.URL_KOTLIN})"

        @JvmStatic
        fun blankTexts() =
            listOf(
                Named.of("empty", ""),
                Named.of("spaces", "   "),
                Named.of("newline and tab", "\n\t"),
            )
    }
}
