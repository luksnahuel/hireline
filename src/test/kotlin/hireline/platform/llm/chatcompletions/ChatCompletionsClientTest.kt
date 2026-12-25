package hireline.platform.llm.chatcompletions

import hireline.platform.errors.UpstreamError
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.ChatRoles
import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.LlmProviderError
import hireline.platform.llm.LlmRateLimitedError
import hireline.platform.llm.LlmTimeoutError
import hireline.testsupport.core.chat.messages.MessageExamples
import hireline.testsupport.platform.llm.FakeLlmProvider
import java.time.Duration
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ChatCompletionsClientTest {
    @Test
    fun `sends authorization header, model, streaming flag, and messages, and streams tokens`() {
        provider.willAnswer("Better engineering hires, ", "less noise.")
        val prompt =
            listOf(
                ChatMessage(ChatRoles.System, MessageExamples.HIRING_BRIEF),
                ChatMessage(ChatRoles.User, MessageExamples.HIRING_BRIEF),
                ChatMessage(ChatRoles.Assistant, MessageExamples.ASSISTANT_CLARIFICATION),
                ChatMessage(ChatRoles.User, MessageExamples.TAGLINE_PROMPT),
            )

        val tokens =
            client.stream(prompt).use { stream -> generateSequence { stream.nextToken() }.toList() }

        assertEquals(listOf("Better engineering hires, ", "less noise."), tokens)
        assertEquals("Bearer ${FakeLlmProvider.API_KEY}", provider.lastAuthorizationHeader)
        assertEquals("hireline-test-model", provider.lastRequest.model)
        assertTrue(provider.lastRequest.stream)
        assertEquals(
            listOf(
                FakeLlmProvider.ProviderMessage("system", MessageExamples.HIRING_BRIEF),
                FakeLlmProvider.ProviderMessage("user", MessageExamples.HIRING_BRIEF),
                FakeLlmProvider.ProviderMessage(
                    "assistant",
                    MessageExamples.ASSISTANT_CLARIFICATION,
                ),
                FakeLlmProvider.ProviderMessage("user", MessageExamples.TAGLINE_PROMPT),
            ),
            provider.lastRequest.messages,
        )
    }

    @ParameterizedTest(name = "baseUrl with {0} streams tokens without double slashes")
    @MethodSource("trailingSlashSuffixes")
    fun `normalizes trailing slashes on baseUrl when calling chat completions`(suffix: String) {
        provider.willAnswer("Better engineering hires, ", "less noise.")

        val tokens =
            createClient(
                    baseUrl = "${provider.baseUrl}$suffix",
                    firstByteTimeout = Duration.ofSeconds(5),
                )
                .use { trailingSlashClient ->
                    trailingSlashClient.stream(singleUserPrompt()).use { stream ->
                        generateSequence { stream.nextToken() }.toList()
                    }
                }

        assertEquals(listOf("Better engineering hires, ", "less noise."), tokens)
    }

    @ParameterizedTest(name = "{0} retries twice and succeeds on third response")
    @MethodSource("transientFailures")
    fun `transient provider failures retry before the first token and succeed`(
        stageFailure: (FakeLlmProvider) -> Unit,
    ) {
        repeat(2) { stageFailure(provider) }
        provider.willAnswer(MessageExamples.REVISED_TAGLINE)

        val tokens =
            retryClient.stream(singleUserPrompt()).use { stream ->
                generateSequence { stream.nextToken() }.toList()
            }

        assertEquals(listOf(MessageExamples.REVISED_TAGLINE), tokens)
    }

    @ParameterizedTest(name = "three consecutive {0} responses fail with {1}")
    @MethodSource("exhaustedTransientFailures")
    fun `three consecutive transient failures exhaust retries without consuming a fourth staged response`(
        stageFailure: (FakeLlmProvider) -> Unit,
        expectedError: Class<out UpstreamError>,
    ) {
        repeat(3) { stageFailure(provider) }
        provider.willAnswer(MessageExamples.REVISED_TAGLINE)

        val error = assertThrows<UpstreamError> { retryClient.stream(singleUserPrompt()) }

        assertInstanceOf(expectedError, error)
    }

    @ParameterizedTest(name = "{0} fails immediately without retrying")
    @MethodSource("nonRetryableFailures")
    fun `non-retryable provider failures fail immediately without consuming a staged recovery response`(
        stageFailure: (FakeLlmProvider) -> Unit,
        expectedStatus: Int,
    ) {
        stageFailure(provider)
        provider.willAnswer(MessageExamples.REVISED_TAGLINE)

        val error = assertThrows<LlmProviderError> { client.stream(singleUserPrompt()) }

        assertEquals(expectedStatus, error.status)
    }

    @Test
    fun `ending the stream without a done marker throws LlmIncompleteAnswerError without retrying`() {
        provider.willEndStreamWithoutDoneAfter("Better engineering hires")
        provider.willAnswer(MessageExamples.REVISED_TAGLINE)

        client.stream(singleUserPrompt()).use { stream ->
            assertEquals("Better engineering hires", stream.nextToken())
            assertThrows<LlmIncompleteAnswerError> { stream.nextToken() }
        }
    }

    @Test
    fun `an empty provider stream throws LlmIncompleteAnswerError without retrying`() {
        provider.willAnswerEmpty()
        provider.willAnswer(MessageExamples.REVISED_TAGLINE)

        client.stream(singleUserPrompt()).use { stream ->
            assertThrows<LlmIncompleteAnswerError> { stream.nextToken() }
        }
    }

    @Test
    fun `closing the token stream mid-answer cancels the upstream provider response`() {
        val paused = provider.willStreamThenPause("Better engineering hires")

        try {
            client.stream(singleUserPrompt()).use { stream ->
                assertEquals("Better engineering hires", stream.nextToken())
            }

            assertTrue(paused.awaitAbort(), "expected upstream provider stream to be aborted")
        } finally {
            paused.release()
        }
    }

    @BeforeAll
    fun startProvider() {
        provider = FakeLlmProvider().apply { start() }
        client = createClient(firstByteTimeout = Duration.ofSeconds(5))
        retryClient = createClient(firstByteTimeout = Duration.ofMillis(150))
    }

    @BeforeEach
    fun resetProvider() {
        provider.forgetEverything()
    }

    @AfterAll
    fun stopProvider() {
        retryClient.close()
        client.close()
        provider.stop()
    }

    private fun createClient(
        firstByteTimeout: Duration,
        baseUrl: String = provider.baseUrl,
    ) =
        ChatCompletionsClient(
            LlmSettings(
                baseUrl = baseUrl,
                apiKey = FakeLlmProvider.API_KEY,
                model = "hireline-test-model",
                firstByteTimeout = firstByteTimeout,
                retryWaits = listOf(Duration.ZERO, Duration.ZERO),
            ),
        )

    private fun singleUserPrompt() =
        listOf(ChatMessage(ChatRoles.User, MessageExamples.TAGLINE_PROMPT))

    private lateinit var provider: FakeLlmProvider
    private lateinit var client: ChatCompletionsClient
    private lateinit var retryClient: ChatCompletionsClient

    companion object {
        @JvmStatic
        fun trailingSlashSuffixes() =
            listOf(
                Named.of("a single trailing slash", "/"),
                Named.of("multiple trailing slashes", "///"),
            )

        @JvmStatic
        fun transientFailures() =
            listOf(
                Named.of("503 error", { p: FakeLlmProvider -> p.willFailWith(503) }),
                Named.of(
                    "429 rate limit",
                    { p: FakeLlmProvider ->
                        p.willFailWith(429, """{"error":{"code":"rate_limit_exceeded"}}""")
                    },
                ),
                Named.of(
                    "first-byte timeout",
                    { p: FakeLlmProvider -> p.willTimeOut(Duration.ofSeconds(1)) },
                ),
            )

        @JvmStatic
        fun exhaustedTransientFailures() =
            listOf(
                Arguments.of(
                    Named.of("503 error", { p: FakeLlmProvider -> p.willFailWith(503) }),
                    LlmProviderError::class.java,
                ),
                Arguments.of(
                    Named.of(
                        "429 rate limit",
                        { p: FakeLlmProvider ->
                            p.willFailWith(429, """{"error":{"code":"rate_limit_exceeded"}}""")
                        },
                    ),
                    LlmRateLimitedError::class.java,
                ),
                Arguments.of(
                    Named.of(
                        "first-byte timeout",
                        { p: FakeLlmProvider -> p.willTimeOut(Duration.ofSeconds(1)) },
                    ),
                    LlmTimeoutError::class.java,
                ),
            )

        @JvmStatic
        fun nonRetryableFailures() =
            listOf(
                Arguments.of(
                    Named.of("400 Bad Request", { p: FakeLlmProvider -> p.willFailWith(400) }),
                    400,
                ),
                Arguments.of(
                    Named.of("401 Unauthorized", { p: FakeLlmProvider -> p.willFailWith(401) }),
                    401,
                ),
                Arguments.of(
                    Named.of("403 Forbidden", { p: FakeLlmProvider -> p.willFailWith(403) }),
                    403,
                ),
                Arguments.of(
                    Named.of(
                        "429 insufficient_quota",
                        { p: FakeLlmProvider ->
                            p.willFailWith(429, """{"error":{"code":"insufficient_quota"}}""")
                        },
                    ),
                    429,
                ),
                Arguments.of(
                    Named.of(
                        "429 credit_balance_exhausted",
                        { p: FakeLlmProvider ->
                            p.willFailWith(429, """{"error":{"type":"credit_balance_exhausted"}}""")
                        },
                    ),
                    429,
                ),
                Arguments.of(
                    Named.of(
                        "429 monthly_spend_limit_exceeded",
                        { p: FakeLlmProvider ->
                            p.willFailWith(
                                429,
                                """{"error":{"code":"monthly_spend_limit_exceeded"}}""",
                            )
                        },
                    ),
                    429,
                ),
            )
    }
}
