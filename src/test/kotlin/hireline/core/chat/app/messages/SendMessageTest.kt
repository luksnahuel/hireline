package hireline.core.chat.app.messages

import hireline.core.chat.app.messages.models.AnswerStream
import hireline.core.chat.domain.messages.EmptyMessageError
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

    @BeforeEach
    fun setUp() {
        Clock.stoppedAt(ConversationExamples.DEFAULT_CREATED_AT)
        repositories = MemoryRepositoryProvider()
        scenario = ScenarioBuilder(repositories)
        chatClient = FakeChatClient()
        handler = SendMessage.Handler(repositories.messages, chatClient)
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
    private lateinit var handler: SendMessage.Handler

    companion object {
        @JvmStatic
        fun blankTexts() =
            listOf(
                Named.of("empty", ""),
                Named.of("spaces", "   "),
                Named.of("newline and tab", "\n\t"),
            )
    }
}
