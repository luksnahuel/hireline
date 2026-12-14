package hireline.platform.llm.chatcompletions

import hireline.platform.errors.UpstreamError
import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.LlmProviderError
import hireline.platform.llm.LlmRateLimitedError
import hireline.platform.llm.LlmTimeoutError
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class RetryPolicyTest {
    @Test
    fun `returns the result immediately on first success without sleeping`() {
        val slept = mutableListOf<Duration>()
        val policy = RetryPolicy(listOf(Duration.ofMillis(100), Duration.ofMillis(500)), slept::add)

        val result = policy.execute { "ready" }

        assertEquals("ready", result)
        assertEquals(emptyList<Duration>(), slept)
    }

    @ParameterizedTest(name = "{0} retries and succeeds")
    @MethodSource("retryableErrors")
    fun `retries retryable upstream errors sleeping for each configured wait before succeeding`(
        error: UpstreamError,
    ) {
        val slept = mutableListOf<Duration>()
        val waits = listOf(Duration.ofMillis(100), Duration.ofMillis(500))
        val policy = RetryPolicy(waits, slept::add)
        val outcomes =
            ArrayDeque<() -> String>(
                listOf({ throw error }, { throw error }, { "recovered" }),
            )

        val result = policy.execute { outcomes.removeFirst()() }

        assertEquals("recovered", result)
        assertEquals(waits, slept)
    }

    @ParameterizedTest(name = "{0} stops after waits are exhausted")
    @MethodSource("retryableErrors")
    fun `rethrows the final retryable error once all configured waits are exhausted`(
        error: UpstreamError,
    ) {
        val slept = mutableListOf<Duration>()
        val waits = listOf(Duration.ofMillis(100), Duration.ofMillis(500))
        val policy = RetryPolicy(waits, slept::add)
        val outcomes =
            ArrayDeque<() -> String>(
                listOf({ throw error }, { throw error }, { throw error }, { "unreachable" }),
            )

        val thrown = assertThrows<UpstreamError> { policy.execute { outcomes.removeFirst()() } }

        assertSame(error, thrown)
        assertEquals(waits, slept)
    }

    @ParameterizedTest(name = "{0} fails immediately")
    @MethodSource("nonRetryableErrors")
    fun `fails immediately without sleeping or retrying on non-retryable upstream errors`(
        error: UpstreamError,
    ) {
        val slept = mutableListOf<Duration>()
        val policy = RetryPolicy(listOf(Duration.ofMillis(100), Duration.ofMillis(500)), slept::add)
        val outcomes = ArrayDeque<() -> String>(listOf({ throw error }, { "unreachable" }))

        val thrown = assertThrows<UpstreamError> { policy.execute { outcomes.removeFirst()() } }

        assertSame(error, thrown)
        assertEquals(emptyList<Duration>(), slept)
    }

    companion object {
        @JvmStatic
        fun retryableErrors() =
            listOf(
                Named.of("timeout", LlmTimeoutError()),
                Named.of("rate limit", LlmRateLimitedError()),
                Named.of("503 provider error", LlmProviderError(503, "service unavailable")),
                Named.of("500 provider error", LlmProviderError(500, "internal error")),
            )

        @JvmStatic
        fun nonRetryableErrors() =
            listOf(
                Named.of("400 provider error", LlmProviderError(400, "bad request")),
                Named.of("401 provider error", LlmProviderError(401, "unauthorized")),
                Named.of("429 billing provider error", LlmProviderError(429, "insufficient_quota")),
                Named.of("incomplete answer", LlmIncompleteAnswerError()),
            )
    }
}
