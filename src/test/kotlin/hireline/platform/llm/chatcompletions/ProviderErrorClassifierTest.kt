package hireline.platform.llm.chatcompletions

import hireline.platform.llm.LlmProviderError
import hireline.platform.llm.LlmRateLimitedError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class ProviderErrorClassifierTest {
    @ParameterizedTest(name = "{0} is classified as a billing/quota LlmProviderError")
    @MethodSource("billingQuotaBodies")
    fun `a 429 with a billing or quota error body is classified as LlmProviderError`(body: String) {
        val error = classifier.errorFor(429, body)

        val providerError = assertInstanceOf(LlmProviderError::class.java, error)
        assertEquals(429, providerError.status)
        assertFalse(providerError.isRetryable)
    }

    @ParameterizedTest(name = "{0} is classified as a transient LlmRateLimitedError")
    @MethodSource("transientRateLimitBodies")
    fun `a 429 without a billing or quota error body is classified as LlmRateLimitedError`(
        body: String,
    ) {
        val error = classifier.errorFor(429, body)

        assertInstanceOf(LlmRateLimitedError::class.java, error)
        assertTrue(error.isRetryable)
    }

    @Test
    fun `non-429 responses classify as LlmProviderError with 5xx retryable and 4xx non-retryable`() {
        val serverError = classifier.errorFor(503, "unavailable")
        val clientError = classifier.errorFor(400, "bad request")

        assertInstanceOf(LlmProviderError::class.java, serverError)
        assertTrue(serverError.isRetryable)
        assertInstanceOf(LlmProviderError::class.java, clientError)
        assertFalse(clientError.isRetryable)
    }

    private val classifier = ProviderErrorClassifier()

    companion object {
        @JvmStatic
        fun billingQuotaBodies() =
            listOf(
                Named.of(
                    "error.code insufficient_quota",
                    """{"error":{"code":"insufficient_quota"}}""",
                ),
                Named.of(
                    "error.type insufficient_quota",
                    """{"error":{"type":"insufficient_quota"}}""",
                ),
                Named.of(
                    "error.code credit_balance_exhausted",
                    """{"error":{"code":"credit_balance_exhausted"}}""",
                ),
                Named.of(
                    "error.type credit_balance_exhausted",
                    """{"error":{"type":"credit_balance_exhausted"}}""",
                ),
                Named.of(
                    "error.code org_spend_limit_exceeded",
                    """{"error":{"code":"org_spend_limit_exceeded"}}""",
                ),
                Named.of(
                    "error.type monthly_spend_limit_exceeded",
                    """{"error":{"type":"monthly_spend_limit_exceeded"}}""",
                ),
            )

        @JvmStatic
        fun transientRateLimitBodies() =
            listOf(
                Named.of("rate_limit_exceeded", """{"error":{"code":"rate_limit_exceeded"}}"""),
                Named.of("empty body", ""),
                Named.of("plain text body", "Too Many Requests"),
                Named.of("empty JSON object", "{}"),
                Named.of(
                    "bare suffix without prefix",
                    """{"error":{"code":"_spend_limit_exceeded"}}""",
                ),
            )
    }
}
