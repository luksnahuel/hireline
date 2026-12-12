package hireline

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
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

@Timeout(60)
@ExtendWith(RunningHireline.Extension::class)
class ChatEndToEndTest(hireline: RunningHireline) {
    private val api = hireline.api
    private val provider = hireline.provider

    @BeforeEach
    fun forgetEarlierProviderCalls() {
        provider.forgetEverything()
    }

    @Test
    fun `starting a conversation creates it with no messages`() {
        val id = api.startConversation()

        assertEquals(
            HirelineApi.ConversationJson(id, messages = emptyList()),
            api.readConversation(id),
        )
    }

    @Test
    fun `sending a message streams the answer back token by token, and stores both messages`() {
        val id = api.startConversation()
        provider.willAnswer("Hello", " there", "!")

        val answer = api.sendMessage(id, "Hi")

        assertEquals(listOf("Hello", " there", "!"), answer.tokens)
        val messages = api.readConversation(id).messages
        assertEquals(messages.last().id, answer.messageId)
        assertEquals(
            listOf("user" to "Hi", "assistant" to "Hello there!"),
            messages.map { it.role to it.text },
        )
    }

    @Test
    fun `reading a conversation returns its messages in order, with their roles`() {
        val id =
            aConversationWhere(
                iSent("Hi", theAssistantAnswered = "Hello!"),
                iSent("How are you?", theAssistantAnswered = "Fine, thanks."),
            )

        val conversation = api.readConversation(id)

        assertEquals(
            listOf(
                "user" to "Hi",
                "assistant" to "Hello!",
                "user" to "How are you?",
                "assistant" to "Fine, thanks.",
            ),
            conversation.messages.map { it.role to it.text },
        )
    }

    @Test
    fun `the second message in a conversation sends the full history to the provider`() {
        val id = aConversationWhere(iSent("Hi", theAssistantAnswered = "Hello!"))
        provider.willAnswer("Fine, thanks.")

        api.sendMessage(id, "How are you?")

        assertEquals(
            listOf(
                ProviderMessage("user", "Hi"),
                ProviderMessage("assistant", "Hello!"),
                ProviderMessage("user", "How are you?"),
            ),
            provider.lastRequest.messages,
        )
    }

    // The name is a MessageFormat pattern, where a single quote has to be doubled.
    @ParameterizedTest(name = "{0} a conversation that doesn''t exist gives a 404")
    @MethodSource("requestsToAConversation")
    fun `reading or sending to a conversation that doesn't exist gives a 404`(
        request: (HirelineApi, String) -> Int,
    ) {
        val missingId = UUID.randomUUID().toString()

        val status = request(api, missingId)

        assertEquals(404, status)
    }

    @ParameterizedTest(name = "{0} a conversation with a malformed id gives a 400")
    @MethodSource("requestsToAConversation")
    fun `reading or sending to a conversation with a malformed id gives a 400`(
        request: (HirelineApi, String) -> Int,
    ) {
        val status = request(api, "not-a-uuid")

        assertEquals(400, status)
    }

    @Test
    fun `sending a blank message gives a 400, and nothing is stored or sent`() {
        val id = api.startConversation()

        val status = api.statusOfSending(id, "   ")

        assertEquals(400, status)
        assertEquals(emptyList<HirelineApi.MessageJson>(), api.readConversation(id).messages)
        assertEquals(0, provider.requestCount)
    }

    @Test
    fun `sending a body that doesn't parse gives a 400`() {
        val id = api.startConversation()

        val status = api.statusOfSendingBody(id, "{not json")

        assertEquals(400, status)
    }

    @Test
    fun `sending without accepting an event stream gives a 406, and nothing is stored or sent`() {
        val id = api.startConversation()

        val status = api.statusOfSendingWithoutEventStream(id, "Hi")

        assertEquals(406, status)
        assertEquals(emptyList<HirelineApi.MessageJson>(), api.readConversation(id).messages)
        assertEquals(0, provider.requestCount)
    }

    @ParameterizedTest(
        name = "A transient provider failure ({0}) retries before the first token and succeeds",
    )
    @MethodSource("transientProviderFailures")
    fun `a transient provider failure retries before the first token and succeeds`(
        queueFailure: (FakeLlmProvider) -> Unit,
    ) {
        val id = api.startConversation()
        repeat(2) { queueFailure(provider) }
        provider.willAnswer("Hello!")

        val answer = api.sendMessage(id, "Hi")

        assertEquals(listOf("Hello!"), answer.tokens)
        assertEquals(
            listOf("user" to "Hi", "assistant" to "Hello!"),
            api.readConversation(id).messages.map { it.role to it.text },
        )
    }

    @ParameterizedTest(name = "Three consecutive {0} responses give {1}, and keep the user message")
    @MethodSource("exhaustedTransientFailures")
    fun `three consecutive transient failures give the mapped gateway error and keep the user message`(
        queueFailure: (FakeLlmProvider) -> Unit,
        expectedStatus: Int,
        expectedError: String,
    ) {
        val id = api.startConversation()
        repeat(3) { queueFailure(provider) }
        provider.willAnswer("Hello!")

        val error = api.sendMessageExpectingError(id, "Hi")

        assertEquals(expectedStatus, error.status)
        assertEquals(expectedError, error.parsed.error)
        assertEquals(
            listOf("user" to "Hi"),
            api.readConversation(id).messages.map { it.role to it.text },
        )
    }

    @ParameterizedTest(
        name =
            "A non-retryable provider failure ({0}) fails immediately with 502, and keeps the user message",
    )
    @MethodSource("nonRetryableProviderFailures")
    fun `a non-retryable provider failure fails immediately with 502, and keeps the user message`(
        queueFailure: (FakeLlmProvider) -> Unit,
    ) {
        val id = api.startConversation()
        queueFailure(provider)
        provider.willAnswer("Hello!")

        val error = api.sendMessageExpectingError(id, "Hi")

        assertEquals(502, error.status)
        assertEquals("LlmProviderError", error.parsed.error)
        assertFalse(error.body.contains(INTERNAL_PROVIDER_DETAIL))
        assertFalse(error.body.contains(FakeLlmProvider.API_KEY))
        assertEquals(
            listOf("user" to "Hi"),
            api.readConversation(id).messages.map { it.role to it.text },
        )
    }

    @Test
    fun `a provider dropping the stream mid-answer sends an error event, does not retry, and discards the partial answer`() {
        val id = api.startConversation()
        provider.willDropStreamAfter("Hello")
        provider.willAnswer("Hello again!")

        val stream = api.sendMessageStream(id, "Hi")

        assertEquals(listOf("Hello"), stream.tokens)
        assertNull(stream.messageId)
        assertEquals("LlmIncompleteAnswerError", stream.error?.error)
        assertEquals(
            listOf("user" to "Hi"),
            api.readConversation(id).messages.map { it.role to it.text },
        )
    }

    @Test
    fun `an empty provider answer sends an error event, does not retry, and stores no assistant message`() {
        val id = api.startConversation()
        provider.willAnswerEmpty()
        provider.willAnswer("Hello again!")

        val stream = api.sendMessageStream(id, "Hi")

        assertEquals(emptyList<String>(), stream.tokens)
        assertNull(stream.messageId)
        assertEquals("LlmIncompleteAnswerError", stream.error?.error)
        assertEquals(
            listOf("user" to "Hi"),
            api.readConversation(id).messages.map { it.role to it.text },
        )
    }

    @Test
    fun `disconnecting mid-stream aborts the provider call and stores no partial answer`() {
        val id = api.startConversation()
        val paused = provider.willStreamThenPause("Hello")

        try {
            api.openMessageStream(id, "Hi").use { stream ->
                assertEquals("Hello", stream.nextToken())
            }

            assertTrue(paused.awaitAbort(), "expected provider stream to be aborted")
            assertEquals(
                listOf("user" to "Hi"),
                api.readConversation(id).messages.map { it.role to it.text },
            )
        } finally {
            paused.release()
        }
    }

    @Test
    fun `sending a second message after a failed turn sends both user messages in order and stores one answer`() {
        val id = aConversationWithAnUnansweredMessage("I'm hiring a backend engineer.")
        provider.willAnswer("Here is a Kotlin and Postgres role description.")

        val answer = api.sendMessage(id, "Focus on Kotlin and Postgres.")

        assertEquals(
            listOf(
                ProviderMessage("user", "I'm hiring a backend engineer."),
                ProviderMessage("user", "Focus on Kotlin and Postgres."),
            ),
            provider.lastRequest.messages,
        )
        assertEquals(listOf("Here is a Kotlin and Postgres role description."), answer.tokens)
        assertEquals(
            listOf(
                "user" to "I'm hiring a backend engineer.",
                "user" to "Focus on Kotlin and Postgres.",
                "assistant" to "Here is a Kotlin and Postgres role description.",
            ),
            api.readConversation(id).messages.map { it.role to it.text },
        )
    }

    @Test
    fun `regenerating after an assistant answer replaces it with a fresh answer`() {
        val id =
            aConversationWhere(
                iSent("Hi", theAssistantAnswered = "Hello!"),
                iSent(
                    "Give me a short tagline for a hiring app",
                    theAssistantAnswered = "Hire faster.",
                ),
            )
        val previousAnswerId = api.readConversation(id).messages.last().id
        provider.willAnswer("Better hires, ", "less noise.")

        val answer = api.regenerate(id)

        assertEquals(
            listOf(
                ProviderMessage("user", "Hi"),
                ProviderMessage("assistant", "Hello!"),
                ProviderMessage("user", "Give me a short tagline for a hiring app"),
            ),
            provider.lastRequest.messages,
        )
        assertEquals(listOf("Better hires, ", "less noise."), answer.tokens)
        val messages = api.readConversation(id).messages
        assertEquals(messages.last().id, answer.messageId)
        assertNotEquals(previousAnswerId, answer.messageId)
        assertEquals(
            listOf(
                "user" to "Hi",
                "assistant" to "Hello!",
                "user" to "Give me a short tagline for a hiring app",
                "assistant" to "Better hires, less noise.",
            ),
            messages.map { it.role to it.text },
        )
    }

    @Test
    fun `regenerating after an unanswered user message generates and stores the assistant answer`() {
        val id = aConversationWithAnUnansweredMessage("Give me a short tagline for a hiring app")
        provider.willAnswer("Better hires, less noise.")

        val answer = api.regenerate(id)

        assertEquals(
            listOf(ProviderMessage("user", "Give me a short tagline for a hiring app")),
            provider.lastRequest.messages,
        )
        assertEquals(listOf("Better hires, less noise."), answer.tokens)
        val messages = api.readConversation(id).messages
        assertEquals(messages.last().id, answer.messageId)
        assertEquals(
            listOf(
                "user" to "Give me a short tagline for a hiring app",
                "assistant" to "Better hires, less noise.",
            ),
            messages.map { it.role to it.text },
        )
    }

    @Test
    fun `regenerating when the provider fails before the first token leaves the previous answer intact`() {
        val id =
            aConversationWhere(
                iSent(
                    "Give me a short tagline for a hiring app",
                    theAssistantAnswered = "Hire faster.",
                ),
            )
        val originalAnswer = api.readConversation(id).messages.last()
        repeat(3) { provider.willFailWith(503) }

        val error = api.regenerateExpectingError(id)

        assertEquals(502, error.status)
        assertEquals("LlmProviderError", error.parsed.error)
        assertEquals(originalAnswer, api.readConversation(id).messages.last())
    }

    @Test
    fun `regenerating when the provider drops the stream mid-answer sends an error event and leaves the previous answer intact`() {
        val id =
            aConversationWhere(
                iSent(
                    "Give me a short tagline for a hiring app",
                    theAssistantAnswered = "Hire faster.",
                ),
            )
        val originalAnswer = api.readConversation(id).messages.last()
        provider.willDropStreamAfter("Better hires")

        val stream = api.regenerateStream(id)

        assertEquals(listOf("Better hires"), stream.tokens)
        assertNull(stream.messageId)
        assertNotNull(stream.error)
        assertEquals("LlmIncompleteAnswerError", stream.error?.error)
        assertEquals(originalAnswer, api.readConversation(id).messages.last())
    }

    @Test
    fun `disconnecting mid-stream while regenerating aborts the provider call and leaves the previous answer intact`() {
        val id =
            aConversationWhere(
                iSent(
                    "Give me a short tagline for a hiring app",
                    theAssistantAnswered = "Hire faster.",
                ),
            )
        val originalAnswer = api.readConversation(id).messages.last()
        val paused = provider.willStreamThenPause("Better hires")

        try {
            api.openRegenerateStream(id).use { stream ->
                assertEquals("Better hires", stream.nextToken())
            }

            assertTrue(paused.awaitAbort(), "expected provider stream to be aborted")
            assertEquals(originalAnswer, api.readConversation(id).messages.last())
        } finally {
            paused.release()
        }
    }

    @Test
    fun `regenerating an empty conversation gives a 400, and the provider receives nothing`() {
        val id = api.startConversation()

        val error = api.regenerateExpectingError(id)

        assertEquals(400, error.status)
        assertEquals("NothingToRegenerateError", error.parsed.error)
        assertEquals(0, provider.requestCount)
    }

    @Test
    fun `regenerating without accepting an event stream gives a 406, and nothing is changed or sent`() {
        val id =
            aConversationWhere(
                iSent(
                    "Give me a short tagline for a hiring app",
                    theAssistantAnswered = "Hire faster.",
                ),
            )
        val originalAnswer = api.readConversation(id).messages.last()
        provider.forgetEverything()

        val status = api.statusOfRegeneratingWithoutEventStream(id)

        assertEquals(406, status)
        assertEquals(originalAnswer, api.readConversation(id).messages.last())
        assertEquals(0, provider.requestCount)
    }

    private fun aConversationWhere(vararg exchanges: Exchange): String {
        val id = api.startConversation()
        for (exchange in exchanges) {
            provider.willAnswer(exchange.answer)
            api.sendMessage(id, exchange.message)
        }
        return id
    }

    private fun aConversationWithAnUnansweredMessage(message: String): String {
        val id = api.startConversation()
        provider.willFailWith(400)
        api.sendMessageExpectingError(id, message)
        return id
    }

    private fun iSent(message: String, theAssistantAnswered: String) =
        Exchange(message, theAssistantAnswered)

    private class Exchange(val message: String, val answer: String)

    companion object {
        private const val INTERNAL_PROVIDER_DETAIL = "upstream-internal-trace-secret"

        @JvmStatic
        fun requestsToAConversation() =
            listOf(
                Named.of("Reading", { api: HirelineApi, id: String -> api.statusOfReading(id) }),
                Named.of(
                    "Sending to",
                    { api: HirelineApi, id: String -> api.statusOfSending(id, "Hi") },
                ),
                Named.of(
                    "Regenerating",
                    { api: HirelineApi, id: String -> api.statusOfRegenerating(id) },
                ),
            )

        @JvmStatic
        fun transientProviderFailures() =
            listOf(
                Named.of("503 error", { p: FakeLlmProvider -> p.willFailWith(503) }),
                Named.of(
                    "429 rate limit",
                    { p: FakeLlmProvider ->
                        p.willFailWith(429, """{"error":{"code":"rate_limit_exceeded"}}""")
                    },
                ),
                Named.of("first-byte timeout", { p: FakeLlmProvider -> p.willTimeOut() }),
            )

        @JvmStatic
        fun exhaustedTransientFailures() =
            listOf(
                Arguments.of(
                    Named.of("503 error", { p: FakeLlmProvider -> p.willFailWith(503) }),
                    502,
                    "LlmProviderError",
                ),
                Arguments.of(
                    Named.of(
                        "429 rate limit",
                        { p: FakeLlmProvider ->
                            p.willFailWith(429, """{"error":{"code":"rate_limit_exceeded"}}""")
                        },
                    ),
                    503,
                    "LlmRateLimitedError",
                ),
                Arguments.of(
                    Named.of("first-byte timeout", { p: FakeLlmProvider -> p.willTimeOut() }),
                    504,
                    "LlmTimeoutError",
                ),
            )

        @JvmStatic
        fun nonRetryableProviderFailures() =
            listOf(
                Named.of(
                    "400 Bad Request",
                    { p: FakeLlmProvider ->
                        p.willFailWith(
                            400,
                            """{"error":{"message":"$INTERNAL_PROVIDER_DETAIL ${FakeLlmProvider.API_KEY}"}}""",
                        )
                    },
                ),
                Named.of(
                    "401 Unauthorized",
                    { p: FakeLlmProvider ->
                        p.willFailWith(
                            401,
                            """{"error":{"message":"Invalid key ${FakeLlmProvider.API_KEY} $INTERNAL_PROVIDER_DETAIL"}}""",
                        )
                    },
                ),
                Named.of(
                    "429 with insufficient_quota",
                    { p: FakeLlmProvider ->
                        p.willFailWith(
                            429,
                            """{"error":{"code":"insufficient_quota","message":"$INTERNAL_PROVIDER_DETAIL"}}""",
                        )
                    },
                ),
                Named.of(
                    "429 with credit_balance_exhausted",
                    { p: FakeLlmProvider ->
                        p.willFailWith(
                            429,
                            """{"error":{"type":"credit_balance_exhausted","message":"$INTERNAL_PROVIDER_DETAIL"}}""",
                        )
                    },
                ),
                Named.of(
                    "429 with monthly_spend_limit_exceeded",
                    { p: FakeLlmProvider ->
                        p.willFailWith(
                            429,
                            """{"error":{"code":"monthly_spend_limit_exceeded","message":"$INTERNAL_PROVIDER_DETAIL"}}""",
                        )
                    },
                ),
            )
    }
}
