package hireline.http.controllers

import hireline.core.chat.domain.conversations.ConversationId
import hireline.core.chat.domain.messages.Roles
import hireline.http.errors.ErrorResponder
import hireline.http.streaming.AnswerSseStreamer
import hireline.testsupport.core.chat.conversations.conversation
import hireline.testsupport.core.chat.messages.MessageExamples
import hireline.testsupport.core.chat.messages.assistantMessage
import hireline.testsupport.core.chat.messages.userMessage
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.core.postings.postings.posting
import hireline.testsupport.platform.llm.FakeLlmProvider
import hireline.testsupport.testing.ApiTest
import hireline.testsupport.testing.HirelineApi
import hireline.testsupport.testing.LogCapture
import java.io.IOException
import java.net.http.HttpTimeoutException
import java.time.Instant
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.slf4j.event.Level

class ChatApiTest : ApiTest() {
    @Test
    fun `POST conversations creates and persists an empty conversation`() {
        val id = api.startConversation()

        val conversation = repositories.conversations.findBy(ConversationId(id))
        assertNotNull(conversation)
        assertEquals(emptyList<Any>(), repositories.messages.historyOf(ConversationId(id)))
    }

    @Test
    fun `GET conversations returns ordered messages with their roles and timestamps`() {
        val firstTimestamp = Instant.parse("2026-03-10T09:01:00Z")
        val secondTimestamp = Instant.parse("2026-03-10T09:02:00Z")
        val conversation = scenario.conversation()
        val first =
            scenario.userMessage(conversation.id, MessageExamples.HIRING_BRIEF) {
                createdAt(firstTimestamp)
            }
        val second =
            scenario.assistantMessage(conversation.id, MessageExamples.ASSISTANT_CLARIFICATION) {
                createdAt(secondTimestamp)
            }

        val response = api.readConversation(conversation.id.toString())

        assertEquals(
            HirelineApi.ConversationJson(
                id = conversation.id.toString(),
                messages =
                    listOf(
                        HirelineApi.MessageJson(
                            first.id.toString(),
                            "user",
                            MessageExamples.HIRING_BRIEF,
                            firstTimestamp.toString(),
                        ),
                        HirelineApi.MessageJson(
                            second.id.toString(),
                            "assistant",
                            MessageExamples.ASSISTANT_CLARIFICATION,
                            secondTimestamp.toString(),
                        ),
                    ),
            ),
            response,
        )
    }

    @Test
    fun `POST messages streams token and done SSE events and persists both messages`() {
        val conversation = scenario.conversation()
        provider.willAnswer("Better engineering hires, ", "less noise.")

        val answer = api.sendMessage(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT)

        assertEquals(listOf("Better engineering hires, ", "less noise."), answer.tokens)
        val stored = repositories.messages.historyOf(conversation.id)
        assertEquals(stored.last().id.toString(), answer.messageId)
        assertEquals(
            listOf(
                Roles.User to MessageExamples.TAGLINE_PROMPT,
                Roles.Assistant to MessageExamples.REVISED_TAGLINE,
            ),
            stored.map { it.role to it.text },
        )
    }

    @Test
    fun `POST messages answers from the stored postings with their public URLs`() {
        scenario.posting {
            title(PostingExamples.TITLE_KOTLIN)
            company(PostingExamples.COMPANY_ACME)
            publicUrl(PostingExamples.URL_KOTLIN)
            remote(true)
            countries(listOf("CL"))
            seniority("senior")
            chunk {
                content(PostingExamples.CHUNK_ABOUT)
                embedding(PostingExamples.vector1024(1))
            }
        }
        val conversation = scenario.conversation()
        provider.willAnswer("Try [1].")

        val answer = api.sendMessage(conversation.id.toString(), MessageExamples.ROLES_QUESTION)

        assertEquals(
            "Try [Senior Kotlin Engineer — Acme Payments](${PostingExamples.URL_KOTLIN}).",
            answer.tokens.joinToString(""),
        )
        val instructions = provider.lastRequest.messages.first()
        assertEquals("system", instructions.role)
        val expectedBlock =
            listOf(
                    "<posting number=\"1\">",
                    "Title: ${PostingExamples.TITLE_KOTLIN}",
                    "Company: ${PostingExamples.COMPANY_ACME}",
                    "Remote: yes",
                    "Countries: CL",
                    "Seniority: senior",
                    "Excerpt:",
                    PostingExamples.CHUNK_ABOUT,
                    "</posting>",
                )
                .joinToString("\n")
        assertTrue(instructions.content.endsWith(expectedBlock), instructions.content)
    }

    @Test
    fun `POST messages searches the postings with the exact question the user asked`() {
        val conversation = scenario.conversation()
        provider.willAnswer(MessageExamples.ASSISTANT_CLARIFICATION)

        api.sendMessage(conversation.id.toString(), MessageExamples.ROLES_QUESTION)

        assertEquals(
            listOf(MessageExamples.ROLES_QUESTION),
            embeddingsProvider.lastRequest.input,
        )
    }

    @Test
    fun `POST regenerate streams token and done SSE events and replaces the last assistant answer`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.TAGLINE_PROMPT) }
        val previousAnswer =
            scenario.assistantMessage(conversation.id, MessageExamples.INITIAL_TAGLINE)
        provider.willAnswer("Better engineering hires, ", "less noise.")

        val answer = api.regenerate(conversation.id.toString())

        assertEquals(listOf("Better engineering hires, ", "less noise."), answer.tokens)
        assertNotEquals(previousAnswer.id.toString(), answer.messageId)
        val stored = repositories.messages.historyOf(conversation.id)
        assertEquals(stored.last().id.toString(), answer.messageId)
        assertEquals(
            listOf(
                Roles.User to MessageExamples.TAGLINE_PROMPT,
                Roles.Assistant to MessageExamples.REVISED_TAGLINE,
            ),
            stored.map { it.role to it.text },
        )
    }

    @Test
    fun `sending a message without accepting text event-stream returns 406 and changes nothing`() {
        val conversation = scenario.conversation()

        val status =
            api.statusOfSendingWithoutEventStream(
                conversation.id.toString(),
                MessageExamples.HIRING_BRIEF,
            )

        assertEquals(406, status)
        assertEquals(emptyList<Any>(), repositories.messages.historyOf(conversation.id))
        assertEquals(emptyList<FakeLlmProvider.ProviderRequest>(), provider.recordedRequests)
    }

    @Test
    fun `regenerating without accepting text event-stream returns 406 and changes nothing`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.TAGLINE_PROMPT) }
        val originalAnswer =
            scenario.assistantMessage(conversation.id, MessageExamples.INITIAL_TAGLINE)

        val status = api.statusOfRegeneratingWithoutEventStream(conversation.id.toString())

        assertEquals(406, status)
        assertEquals(
            originalAnswer.snapshot(),
            repositories.messages.historyOf(conversation.id).last().snapshot(),
        )
        assertEquals(emptyList<FakeLlmProvider.ProviderRequest>(), provider.recordedRequests)
    }

    @Test
    fun `sending malformed JSON returns 400 with InvalidBodyError`() {
        val conversation = scenario.conversation()

        val error = api.sendMessageBodyExpectingError(conversation.id.toString(), "{not json")

        assertEquals(400, error.status)
        assertEquals("InvalidBodyError", error.parsed.error)
    }

    @ParameterizedTest(
        name = "{0} a missing conversation returns 404 with ConversationNotFoundError",
    )
    @MethodSource("missingConversationRequests")
    fun `NotFoundError maps to 404 with its error class name`(
        request: (HirelineApi, String) -> HirelineApi.HttpError,
    ) {
        val missingId = UUID.randomUUID().toString()

        val error = request(api, missingId)

        assertEquals(404, error.status)
        assertEquals("ConversationNotFoundError", error.parsed.error)
    }

    @ParameterizedTest(name = "{0} returns 400 with {1}")
    @MethodSource("domainErrorRequests")
    fun `DomainError maps to 400 with its error class name`(
        request: (HirelineApi, String) -> HirelineApi.HttpError,
        expectedError: String,
    ) {
        val conversation = scenario.conversation()

        val error = request(api, conversation.id.toString())

        assertEquals(400, error.status)
        assertEquals(expectedError, error.parsed.error)
    }

    @ParameterizedTest(name = "{0} maps to HTTP {1} with {2}")
    @MethodSource("preFirstTokenUpstreamErrors")
    fun `pre-first-token UpstreamError logs diagnostics and maps to gateway status without leaking internals`(
        stageFailure: (FakeLlmProvider) -> Unit,
        expectedStatus: Int,
        expectedError: String,
        expectedDiagnostic: String,
        expectedCauseClass: String?,
    ) {
        val conversation = scenario.conversation()
        repeat(3) { stageFailure(provider) }

        val (error, logs) =
            LogCapture.capture(ErrorResponder::class) {
                api.sendMessageExpectingError(
                    conversation.id.toString(),
                    MessageExamples.HIRING_BRIEF,
                )
            }

        assertEquals(expectedStatus, error.status)
        assertEquals(expectedError, error.parsed.error)
        assertFalse(error.body.contains(expectedDiagnostic))
        assertFalse(error.body.contains(INTERNAL_PROVIDER_DETAIL))
        assertFalse(error.body.contains(FakeLlmProvider.API_KEY))
        val warning = logs.single()
        assertEquals(Level.WARN, warning.level)
        assertTrue(warning.message.contains("POST"))
        assertTrue(warning.message.contains("/conversations/${conversation.id}/messages"))
        assertTrue(warning.message.contains(expectedError))
        assertTrue(warning.message.contains(expectedDiagnostic))
        if (expectedCauseClass == null) {
            assertNull(warning.throwable)
        } else {
            val cause = requireNotNull(warning.throwable)
            assertEquals(expectedCauseClass, cause.className)
            val causeMessage = requireNotNull(cause.message)
            assertTrue(causeMessage.contains(expectedDiagnostic))
            assertFalse(error.body.contains(causeMessage))
        }
        assertEquals(
            listOf(Roles.User to MessageExamples.HIRING_BRIEF),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @Test
    fun `provider ending the stream without a done marker logs diagnostics and emits token then error SSE event with no done event`() {
        val conversation = scenario.conversation()
        provider.willEndStreamWithoutDoneAfter("Better engineering hires")

        val (stream, logs) =
            LogCapture.capture(AnswerSseStreamer::class) {
                api.sendMessageStream(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT)
            }

        assertEquals(listOf("Better engineering hires"), stream.tokens)
        assertNull(stream.messageId)
        assertEquals("LlmIncompleteAnswerError", stream.error?.error)
        val warning = logs.single()
        assertEquals(Level.WARN, warning.level)
        assertTrue(warning.message.contains("POST"))
        assertTrue(warning.message.contains("/conversations/${conversation.id}/messages"))
        assertTrue(warning.message.contains("LlmIncompleteAnswerError"))
        assertTrue(warning.message.contains("end-of-stream marker"))
        assertNull(warning.throwable)
        assertEquals(
            listOf(Roles.User to MessageExamples.TAGLINE_PROMPT),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @Test
    fun `provider breaking the connection mid-answer logs the cause and emits token then redacted error SSE event`() {
        val conversation = scenario.conversation()
        provider.willBreakConnectionAfter("Better engineering hires")

        val (stream, logs) =
            LogCapture.capture(AnswerSseStreamer::class) {
                api.sendMessageStream(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT)
            }

        assertEquals(listOf("Better engineering hires"), stream.tokens)
        assertNull(stream.messageId)
        val error = requireNotNull(stream.error)
        assertEquals("LlmIncompleteAnswerError", error.error)
        assertEquals("The LLM provider's stream was interrupted", error.message)
        val warning = logs.single()
        assertEquals(Level.WARN, warning.level)
        assertTrue(warning.message.contains("POST"))
        assertTrue(warning.message.contains("/conversations/${conversation.id}/messages"))
        assertTrue(warning.message.contains("LlmIncompleteAnswerError"))
        assertTrue(warning.message.contains("The LLM provider's stream was interrupted"))
        val cause = requireNotNull(warning.throwable)
        assertTrue(
            IOException::class.java.isAssignableFrom(Class.forName(cause.className)),
            "Expected IOException cause, got ${cause.className}",
        )
        val causeMessage = requireNotNull(cause.message)
        assertFalse(causeMessage.isBlank())
        assertFalse(error.message.contains(causeMessage))
        assertEquals(
            listOf(Roles.User to MessageExamples.TAGLINE_PROMPT),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @Test
    fun `empty provider answer logs diagnostics and emits error SSE event with no done event`() {
        val conversation = scenario.conversation()
        provider.willAnswerEmpty()

        val (stream, logs) =
            LogCapture.capture(AnswerSseStreamer::class) {
                api.sendMessageStream(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT)
            }

        assertEquals(emptyList<String>(), stream.tokens)
        assertNull(stream.messageId)
        assertEquals("LlmIncompleteAnswerError", stream.error?.error)
        val warning = logs.single()
        assertEquals(Level.WARN, warning.level)
        assertTrue(warning.message.contains("POST"))
        assertTrue(warning.message.contains("/conversations/${conversation.id}/messages"))
        assertTrue(warning.message.contains("LlmIncompleteAnswerError"))
        assertTrue(warning.message.contains("empty answer"))
        assertNull(warning.throwable)
        assertEquals(
            listOf(Roles.User to MessageExamples.TAGLINE_PROMPT),
            repositories.messages.historyOf(conversation.id).map { it.role to it.text },
        )
    }

    @Test
    fun `client disconnect mid-stream aborts the upstream provider call and discards partial answer`() {
        val conversation = scenario.conversation()
        val paused = provider.willStreamThenPause("Better engineering hires")

        try {
            api.openMessageStream(conversation.id.toString(), MessageExamples.TAGLINE_PROMPT).use {
                stream ->
                assertEquals("Better engineering hires", stream.nextToken())
            }

            assertTrue(paused.awaitAbort(), "expected provider stream to be aborted")
            assertEquals(
                listOf(Roles.User to MessageExamples.TAGLINE_PROMPT),
                repositories.messages.historyOf(conversation.id).map { it.role to it.text },
            )
        } finally {
            paused.release()
        }
    }

    @Test
    fun `client disconnect mid-regeneration aborts the upstream provider call and preserves previous answer`() {
        val conversation = scenario.conversation { userMessage(MessageExamples.TAGLINE_PROMPT) }
        val originalAnswer =
            scenario.assistantMessage(conversation.id, MessageExamples.INITIAL_TAGLINE)
        val paused = provider.willStreamThenPause("Better engineering hires")

        try {
            api.openRegenerateStream(conversation.id.toString()).use { stream ->
                assertEquals("Better engineering hires", stream.nextToken())
            }

            assertTrue(paused.awaitAbort(), "expected provider stream to be aborted")
            assertEquals(
                originalAnswer.snapshot(),
                repositories.messages.historyOf(conversation.id).last().snapshot(),
            )
        } finally {
            paused.release()
        }
    }

    @BeforeEach
    fun embedTheQuestion() {
        embeddingsProvider.willReturn(listOf(PostingExamples.vector1024(1).toFloatList()))
    }

    companion object {
        private const val INTERNAL_PROVIDER_DETAIL = "upstream-internal-trace-secret"

        @JvmStatic
        fun missingConversationRequests() =
            listOf(
                Named.of(
                    "Reading",
                    { api: HirelineApi, id: String -> api.readConversationExpectingError(id) },
                ),
                Named.of(
                    "Sending to",
                    { api: HirelineApi, id: String ->
                        api.sendMessageExpectingError(id, MessageExamples.HIRING_BRIEF)
                    },
                ),
                Named.of(
                    "Regenerating",
                    { api: HirelineApi, id: String -> api.regenerateExpectingError(id) },
                ),
            )

        @JvmStatic
        fun domainErrorRequests() =
            listOf(
                Arguments.of(
                    Named.of(
                        "Reading with malformed id",
                        { api: HirelineApi, _: String ->
                            api.readConversationExpectingError("not-a-uuid")
                        },
                    ),
                    "InvalidIdError",
                ),
                Arguments.of(
                    Named.of(
                        "Sending blank message",
                        { api: HirelineApi, id: String ->
                            api.sendMessageExpectingError(id, "   ")
                        },
                    ),
                    "EmptyMessageError",
                ),
                Arguments.of(
                    Named.of(
                        "Regenerating empty conversation",
                        { api: HirelineApi, id: String -> api.regenerateExpectingError(id) },
                    ),
                    "NothingToRegenerateError",
                ),
            )

        @JvmStatic
        fun preFirstTokenUpstreamErrors() =
            listOf(
                Arguments.of(
                    Named.of(
                        "503 provider error",
                        { p: FakeLlmProvider ->
                            p.willFailWith(
                                503,
                                """{"error":{"message":"$INTERNAL_PROVIDER_DETAIL ${FakeLlmProvider.API_KEY}"}}""",
                            )
                        },
                    ),
                    502,
                    "LlmProviderError",
                    INTERNAL_PROVIDER_DETAIL,
                    null,
                ),
                Arguments.of(
                    Named.of(
                        "401 unauthorized provider error",
                        { p: FakeLlmProvider ->
                            p.willFailWith(
                                401,
                                """{"error":{"message":"Invalid key ${FakeLlmProvider.API_KEY} $INTERNAL_PROVIDER_DETAIL"}}""",
                            )
                        },
                    ),
                    502,
                    "LlmProviderError",
                    INTERNAL_PROVIDER_DETAIL,
                    null,
                ),
                Arguments.of(
                    Named.of(
                        "429 rate limit",
                        { p: FakeLlmProvider ->
                            p.willFailWith(
                                429,
                                """{"error":{"code":"rate_limit_exceeded","message":"$INTERNAL_PROVIDER_DETAIL"}}""",
                            )
                        },
                    ),
                    503,
                    "LlmRateLimitedError",
                    INTERNAL_PROVIDER_DETAIL,
                    null,
                ),
                Arguments.of(
                    Named.of("first-byte timeout", { p: FakeLlmProvider -> p.willTimeOut() }),
                    504,
                    "LlmTimeoutError",
                    "request timed out",
                    HttpTimeoutException::class.java.name,
                ),
            )
    }
}
