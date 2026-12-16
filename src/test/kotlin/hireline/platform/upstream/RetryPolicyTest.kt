package hireline.platform.upstream

import hireline.platform.errors.UpstreamError
import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.errors.UpstreamTimeoutError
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

    @Test
    fun `propagates non-UpstreamError exceptions immediately without sleeping or retrying`() {
        val slept = mutableListOf<Duration>()
        val policy = RetryPolicy(listOf(Duration.ofMillis(100), Duration.ofMillis(500)), slept::add)
        val bug = IllegalStateException("unexpected failure")
        val outcomes = ArrayDeque<() -> String>(listOf({ throw bug }, { "unreachable" }))

        val thrown =
            assertThrows<IllegalStateException> { policy.execute { outcomes.removeFirst()() } }

        assertSame(bug, thrown)
        assertEquals(emptyList<Duration>(), slept)
    }

    @Test
    fun `with empty waits executes once and rethrows retryable errors without sleeping`() {
        val slept = mutableListOf<Duration>()
        val policy = RetryPolicy(emptyList(), slept::add)
        val retryable = StubUpstreamError(isRetryable = true, message = "transient failure")
        val outcomes = ArrayDeque<() -> String>(listOf({ throw retryable }, { "unreachable" }))

        val success = policy.execute { "immediate" }
        val thrown = assertThrows<UpstreamError> { policy.execute { outcomes.removeFirst()() } }

        assertEquals("immediate", success)
        assertSame(retryable, thrown)
        assertEquals(emptyList<Duration>(), slept)
    }

    private class StubUpstreamError(override val isRetryable: Boolean, message: String) :
        UpstreamError(clientMessage = message)

    companion object {
        @JvmStatic
        fun retryableErrors() =
            listOf(
                Named.of("timeout", UpstreamTimeoutError("timed out")),
                Named.of("rate limit", UpstreamRateLimitedError("rate limited")),
                Named.of(
                    "retryable upstream error",
                    StubUpstreamError(isRetryable = true, message = "service unavailable"),
                ),
            )

        @JvmStatic
        fun nonRetryableErrors() =
            listOf(
                Named.of("default upstream error", UpstreamError("bad request")),
                Named.of(
                    "non-retryable upstream error",
                    StubUpstreamError(isRetryable = false, message = "invalid response"),
                ),
            )
    }
}
