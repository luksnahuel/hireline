package hireline.platform.embeddings.openai

import hireline.platform.embeddings.Embedding
import hireline.platform.embeddings.EmbeddingsProviderError
import hireline.platform.embeddings.EmbeddingsRateLimitedError
import hireline.platform.embeddings.EmbeddingsTimeoutError
import hireline.platform.errors.UpstreamError
import hireline.testsupport.platform.embeddings.FakeEmbeddingsProvider
import java.time.Duration
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
class OpenAiEmbeddingsClientTest {
    @Test
    fun `sends authorization header, model, and input chunks and returns ordered embeddings`() {
        val firstVector = listOf(0.12f, -0.5f, 3.0e-7f)
        val secondVector = listOf(-0.25f, 0.8f, 0.01f)
        val thirdVector = listOf(0.99f, 0.0f, -0.42f)
        provider.willReturn(listOf(firstVector, secondVector, thirdVector))
        val chunks =
            listOf(
                "Senior Kotlin Engineer — Acme Payments | About\nBuild resilient payment services.",
                "Senior Kotlin Engineer — Acme Payments | Requirements\n5+ years with Kotlin and Postgres.",
                "Senior Kotlin Engineer — Acme Payments | Benefits\nRemote-first engineering team.",
            )

        val result = client.embed(chunks)

        assertEquals(TEST_MODEL, result.model)
        assertEquals(
            listOf(
                Embedding(firstVector.toFloatArray()),
                Embedding(secondVector.toFloatArray()),
                Embedding(thirdVector.toFloatArray()),
            ),
            result.embeddings,
        )
        assertEquals("Bearer ${FakeEmbeddingsProvider.API_KEY}", provider.lastAuthorizationHeader)
        assertEquals(TEST_MODEL, provider.lastRequest.model)
        assertEquals(chunks, provider.lastRequest.input)
    }

    @ParameterizedTest(name = "baseUrl with {0} embeds without double slashes")
    @MethodSource("trailingSlashSuffixes")
    fun `normalizes trailing slashes on baseUrl before posting embeddings`(suffix: String) {
        val vector = listOf(0.5f, -0.5f, 0.25f)
        provider.willReturn(listOf(vector))

        createClient(baseUrl = "${provider.baseUrl}$suffix").use { customClient ->
            val result = customClient.embed(listOf("Staff Backend Engineer — Horizon"))

            assertEquals(listOf(Embedding(vector.toFloatArray())), result.embeddings)
        }
    }

    @Test
    fun `sorts out-of-order provider items by their index`() {
        val vectorZero = listOf(0.1f, 0.2f, 0.3f)
        val vectorOne = listOf(0.4f, 0.5f, 0.6f)
        val vectorTwo = listOf(0.7f, 0.8f, 0.9f)
        provider.willReturnIndexed(listOf(2 to vectorTwo, 0 to vectorZero, 1 to vectorOne))

        val result = client.embed(listOf("chunk zero", "chunk one", "chunk two"))

        assertEquals(
            listOf(
                Embedding(vectorZero.toFloatArray()),
                Embedding(vectorOne.toFloatArray()),
                Embedding(vectorTwo.toFloatArray()),
            ),
            result.embeddings,
        )
    }

    @Test
    fun `splits large inputs into configured batchSize requests and preserves input order`() {
        val inputs = (1..70).map { index -> "Job posting chunk #$index for backend engineer" }
        val expectedVectors = inputs.indices.map { index -> listOf(index.toFloat(), -0.5f, 0.25f) }
        provider.willReturn(expectedVectors.subList(0, 32))
        provider.willReturn(expectedVectors.subList(32, 64))
        provider.willReturn(expectedVectors.subList(64, 70))

        val result = client.embed(inputs)

        assertEquals(listOf(32, 32, 6), provider.recordedRequests.map { it.input.size })
        assertEquals(
            expectedVectors.map { Embedding(it.toFloatArray()) },
            result.embeddings,
        )
    }

    @Test
    fun `returns empty result without making outbound requests when input is empty`() {
        val result = client.embed(emptyList())

        assertEquals(TEST_MODEL, result.model)
        assertEquals(emptyList<Embedding>(), result.embeddings)
        assertEquals(emptyList<FakeEmbeddingsProvider.ProviderRequest>(), provider.recordedRequests)
    }

    @Test
    fun `retries mid-sequence transient failure on a later batch and preserves full batch order`() {
        val batch1 = listOf(listOf(0.1f, 0.2f, 0.3f), listOf(0.4f, 0.5f, 0.6f))
        val batch2 = listOf(listOf(0.7f, 0.8f, 0.9f), listOf(0.2f, 0.3f, 0.4f))
        provider.willReturn(batch1)
        provider.willFailWith(503, "temporarily unavailable")
        provider.willReturn(batch2)

        createClient(batchSize = 2).use { batchedClient ->
            val result = batchedClient.embed(listOf("chunk 1", "chunk 2", "chunk 3", "chunk 4"))

            assertEquals(
                (batch1 + batch2).map { Embedding(it.toFloatArray()) },
                result.embeddings,
            )
        }
    }

    @ParameterizedTest(name = "{0} retries twice and succeeds")
    @MethodSource("transientFailureStagers")
    fun `retries transient failures and succeeds when a later attempt works`(
        stageFailure: (FakeEmbeddingsProvider) -> Unit,
    ) {
        val recovered = listOf(0.3f, 0.4f, 0.5f)
        stageFailure(provider)
        stageFailure(provider)
        provider.willReturn(listOf(recovered))

        val result = retryClient.embed(listOf("Platform Engineer — Acme"))

        assertEquals(listOf(Embedding(recovered.toFloatArray())), result.embeddings)
    }

    @ParameterizedTest(name = "{0} stops retrying after configured delays are exhausted")
    @MethodSource("transientExhaustionCases")
    fun `stops retrying after all configured retry delays are exhausted`(
        stageFailure: (FakeEmbeddingsProvider) -> Unit,
        expectedErrorType: Class<out UpstreamError>,
    ) {
        stageFailure(provider)
        stageFailure(provider)
        stageFailure(provider)
        provider.willReturn(listOf(listOf(0.1f, 0.2f, 0.3f)))

        val thrown =
            assertThrows<UpstreamError> { retryClient.embed(listOf("Platform Engineer — Acme")) }

        assertInstanceOf(expectedErrorType, thrown)
    }

    @ParameterizedTest(name = "{0} fails immediately without retrying")
    @MethodSource("nonRetryableProviderFailures")
    fun `fails fast on non-retryable HTTP errors keeping raw provider body internal`(
        status: Int,
        body: String,
    ) {
        provider.willFailWith(status, body)
        provider.willReturn(listOf(listOf(0.1f, 0.2f, 0.3f)))

        val error =
            assertThrows<EmbeddingsProviderError> {
                retryClient.embed(listOf("Platform Engineer — Acme"))
            }

        assertEquals("The embeddings provider failed", error.clientMessage)
        assertFalse(error.clientMessage.contains("sensitive-provider-detail"))
        assertTrue(error.message!!.contains("sensitive-provider-detail"))
        assertFalse(error.isRetryable)
    }

    @Test
    fun `redacts raw provider body in EmbeddingsRateLimitedError clientMessage while retaining internal details`() {
        val rawBody =
            """{"error":{"code":"rate_limit_exceeded","message":"sensitive-provider-detail"}}"""
        repeat(3) { provider.willFailWith(429, rawBody) }

        val error =
            assertThrows<EmbeddingsRateLimitedError> {
                retryClient.embed(listOf("Platform Engineer — Acme"))
            }

        assertEquals("The embeddings provider is temporarily rate limited", error.clientMessage)
        assertFalse(error.clientMessage.contains("sensitive-provider-detail"))
        assertTrue(error.message!!.contains("sensitive-provider-detail"))
        assertTrue(error.isRetryable)
    }

    @Test
    fun `redacts internal cause details in EmbeddingsTimeoutError clientMessage while keeping error retryable`() {
        repeat(3) { provider.willTimeOut(Duration.ofSeconds(2)) }

        val timeoutFromClient =
            assertThrows<EmbeddingsTimeoutError> {
                retryClient.embed(listOf("Platform Engineer — Acme"))
            }
        val directTimeout = EmbeddingsTimeoutError(RuntimeException("internal-socket-detail"))

        assertEquals(
            "The embeddings provider didn't answer in time",
            timeoutFromClient.clientMessage,
        )
        assertTrue(timeoutFromClient.isRetryable)
        assertFalse(directTimeout.clientMessage.contains("internal-socket-detail"))
        assertTrue(directTimeout.message!!.contains("internal-socket-detail"))
        assertTrue(directTimeout.isRetryable)
    }

    @Test
    fun `fails with EmbeddingsProviderError when returned embedding count mismatches input size`() {
        provider.willReturn(listOf(listOf(0.1f, 0.2f, 0.3f), listOf(0.4f, 0.5f, 0.6f)))
        provider.willReturn(
            listOf(
                listOf(0.1f, 0.2f, 0.3f),
                listOf(0.4f, 0.5f, 0.6f),
                listOf(0.7f, 0.8f, 0.9f),
            ),
        )

        val error =
            assertThrows<EmbeddingsProviderError> {
                client.embed(listOf("chunk 1", "chunk 2", "chunk 3"))
            }

        assertEquals("The embeddings provider failed", error.clientMessage)
        assertFalse(error.isRetryable)
    }

    @ParameterizedTest(name = "{0} throws non-retryable EmbeddingsProviderError")
    @MethodSource("invalidIndexedResponses")
    fun `rejects duplicate or non-contiguous embedding indices without retrying`(
        items: List<Pair<Int, List<Float>>>,
    ) {
        provider.willReturnIndexed(items)
        provider.willReturn(listOf(listOf(0.1f, 0.2f, 0.3f), listOf(0.4f, 0.5f, 0.6f)))

        val error =
            assertThrows<EmbeddingsProviderError> {
                client.embed(listOf("chunk zero", "chunk one"))
            }

        assertEquals("The embeddings provider failed", error.clientMessage)
        assertFalse(error.isRetryable)
    }

    @Test
    fun `fails with EmbeddingsProviderError when an embedding has unexpected dimensions`() {
        createClient(expectedDimensions = 1024).use { dimClient ->
            provider.willReturn(listOf(List(768) { 0.1f }))
            provider.willReturn(listOf(List(1024) { 0.1f }))

            val error =
                assertThrows<EmbeddingsProviderError> {
                    dimClient.embed(listOf("Senior Kotlin Engineer"))
                }

            assertEquals("The embeddings provider failed", error.clientMessage)
            assertFalse(error.isRetryable)
        }
    }

    @ParameterizedTest(name = "{0} throws non-retryable EmbeddingsProviderError")
    @MethodSource("unusableResponseBodies")
    fun `rejects malformed JSON and non-finite embedding values without retrying`(rawBody: String) {
        provider.willReturnRaw(rawBody)
        provider.willReturn(listOf(listOf(0.1f, 0.2f, 0.3f)))

        val error =
            assertThrows<EmbeddingsProviderError> {
                client.embed(listOf("Senior Kotlin Engineer"))
            }

        assertFalse(error.isRetryable)
    }

    @Test
    fun `EmbeddingSettings toString redacts the API key`() {
        val settings =
            EmbeddingSettings(
                baseUrl = "https://api.example.com/v1/",
                apiKey = "sk-live-secret-key-999",
                model = "text-embedding-3-small",
            )

        val formatted = settings.toString()

        assertFalse(formatted.contains("sk-live-secret-key-999"))
        assertTrue(formatted.contains("https://api.example.com/v1"))
        assertTrue(formatted.contains("text-embedding-3-small"))
    }

    @ParameterizedTest(name = "rejects {0}")
    @MethodSource("invalidEmbeddingSettings")
    fun `EmbeddingSettings rejects non-positive expectedDimensions or batchSize`(
        expectedDimensions: Int,
        batchSize: Int,
    ) {
        assertThrows<IllegalArgumentException> {
            EmbeddingSettings(
                baseUrl = "https://api.example.com/v1",
                apiKey = FakeEmbeddingsProvider.API_KEY,
                model = TEST_MODEL,
                expectedDimensions = expectedDimensions,
                batchSize = batchSize,
            )
        }
    }

    @BeforeAll
    fun startProvider() {
        provider = FakeEmbeddingsProvider().apply { start() }
        client = createClient(requestTimeout = Duration.ofSeconds(5))
        retryClient = createClient(requestTimeout = Duration.ofMillis(150))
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
        baseUrl: String = provider.baseUrl,
        expectedDimensions: Int = TEST_DIMENSIONS,
        batchSize: Int = 32,
        requestTimeout: Duration = Duration.ofSeconds(5),
    ) =
        OpenAiEmbeddingsClient(
            EmbeddingSettings(
                baseUrl = baseUrl,
                apiKey = FakeEmbeddingsProvider.API_KEY,
                model = TEST_MODEL,
                expectedDimensions = expectedDimensions,
                batchSize = batchSize,
                requestTimeout = requestTimeout,
                retryDelays = listOf(Duration.ZERO, Duration.ZERO),
            ),
        )

    private lateinit var provider: FakeEmbeddingsProvider
    private lateinit var client: OpenAiEmbeddingsClient
    private lateinit var retryClient: OpenAiEmbeddingsClient

    companion object {
        private const val TEST_MODEL = "hireline-test-embeddings"
        private const val TEST_DIMENSIONS = 3

        @JvmStatic
        fun trailingSlashSuffixes() =
            listOf(Named.of("single trailing slash", "/"), Named.of("double trailing slash", "//"))

        @JvmStatic
        fun transientFailureStagers(): List<Named<(FakeEmbeddingsProvider) -> Unit>> =
            listOf(
                Named.of("429 rate limit") { p ->
                    p.willFailWith(429, """{"error":{"code":"rate_limit_exceeded"}}""")
                },
                Named.of("503 server error") { p ->
                    p.willFailWith(503, "temporarily unavailable")
                },
                Named.of("request timeout") { p -> p.willTimeOut(Duration.ofSeconds(2)) },
                Named.of("dropped connection") { p -> p.willDropConnection() },
            )

        @JvmStatic
        fun transientExhaustionCases(): List<Arguments> =
            listOf(
                Arguments.of(
                    Named.of("429 rate limit") { p: FakeEmbeddingsProvider ->
                        p.willFailWith(429, """{"error":{"code":"rate_limit_exceeded"}}""")
                    },
                    EmbeddingsRateLimitedError::class.java,
                ),
                Arguments.of(
                    Named.of("503 server error") { p: FakeEmbeddingsProvider ->
                        p.willFailWith(503, "service unavailable")
                    },
                    EmbeddingsProviderError::class.java,
                ),
                Arguments.of(
                    Named.of("request timeout") { p: FakeEmbeddingsProvider ->
                        p.willTimeOut(Duration.ofSeconds(2))
                    },
                    EmbeddingsTimeoutError::class.java,
                ),
                Arguments.of(
                    Named.of("dropped connection") { p: FakeEmbeddingsProvider ->
                        p.willDropConnection()
                    },
                    EmbeddingsProviderError::class.java,
                ),
            )

        @JvmStatic
        fun nonRetryableProviderFailures() =
            listOf(
                Arguments.of(
                    Named.of("400 bad request", 400),
                    """{"error":{"message":"sensitive-provider-detail: bad input"}}""",
                ),
                Arguments.of(
                    Named.of("401 unauthorized", 401),
                    """{"error":{"message":"sensitive-provider-detail: invalid key"}}""",
                ),
                Arguments.of(
                    Named.of("429 insufficient_quota", 429),
                    """{"error":{"code":"insufficient_quota","message":"sensitive-provider-detail: quota exhausted"}}""",
                ),
            )

        @JvmStatic
        fun invalidIndexedResponses() =
            listOf(
                Named.of(
                    "duplicate indices [0, 0]",
                    listOf(0 to listOf(0.1f, 0.2f, 0.3f), 0 to listOf(0.4f, 0.5f, 0.6f)),
                ),
                Named.of(
                    "non-contiguous indices [1, 2]",
                    listOf(1 to listOf(0.1f, 0.2f, 0.3f), 2 to listOf(0.4f, 0.5f, 0.6f)),
                ),
            )

        @JvmStatic
        fun invalidEmbeddingSettings() =
            listOf(
                Arguments.of(Named.of("zero expectedDimensions", 0), 32),
                Arguments.of(Named.of("negative expectedDimensions", -1), 32),
                Arguments.of(Named.of("zero batchSize", 1024), 0),
                Arguments.of(Named.of("negative batchSize", 1024), -5),
            )

        @JvmStatic
        fun unusableResponseBodies() =
            listOf(
                Named.of("malformed JSON", "{not valid json"),
                Named.of(
                    "literal NaN in JSON",
                    """{"data":[{"index":0,"embedding":[0.1,NaN,0.3]}]}""",
                ),
                Named.of(
                    "float overflow to Infinity",
                    """{"data":[{"index":0,"embedding":[0.1,1e40,0.3]}]}""",
                ),
            )
    }
}
