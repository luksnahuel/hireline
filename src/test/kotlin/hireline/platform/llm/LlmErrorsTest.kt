package hireline.platform.llm

import hireline.platform.errors.UpstreamError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

class LlmErrorsTest {
    @Test
    fun `LlmProviderError includes status and single-line body snippet while keeping clientMessage generic`() {
        val body =
            """
            {
              "error": {
                "message": "Invalid API key provided",
                "type": "invalid_request_error"
              }
            }
            """
                .trimIndent()

        val error = LlmProviderError(401, body)

        assertEquals(
            """The LLM provider answered 401: { "error": { "message": "Invalid API key provided", "type": "invalid_request_error" } }""",
            error.message,
        )
        assertEquals("The LLM provider failed", error.clientMessage)
        assertFalse(error.clientMessage.contains("Invalid API key"))
    }

    @Test
    fun `LlmRateLimitedError includes single-line body snippet while keeping clientMessage generic`() {
        val body = "  Rate limit reached for gpt-4o.\r\n\r\nPlease retry after 20s.  "

        val error = LlmRateLimitedError(body)

        assertEquals(
            "The LLM provider rate-limited the request: Rate limit reached for gpt-4o. Please retry after 20s.",
            error.message,
        )
        assertEquals("The LLM provider is temporarily rate limited", error.clientMessage)
        assertFalse(error.clientMessage.contains("gpt-4o"))
    }

    @ParameterizedTest(name = "{0} truncates bodies longer than 500 chars cleanly with ellipsis")
    @MethodSource("errorFactories")
    fun `bodies longer than 500 characters truncate cleanly with an ellipsis`(
        createError: (String) -> UpstreamError,
        expectedPrefix: String,
        expectedClientMessage: String,
    ) {
        val body = "upstream gateway rejected request: " + "diagnostic-token ".repeat(40)

        val error = createError(body)

        val message = requireNotNull(error.message)
        assertTrue(message.startsWith("$expectedPrefix: "), "Unexpected message: $message")
        val snippet = message.removePrefix("$expectedPrefix: ")
        assertTrue(snippet.endsWith("..."), "Expected ellipsis at end of snippet: $snippet")
        assertFalse(snippet.endsWith(" ..."), "Expected no space before ellipsis: $snippet")
        assertTrue(snippet.length <= 500, "Expected snippet <= 500 chars, got ${snippet.length}")
        assertEquals(expectedClientMessage, error.clientMessage)
        assertFalse(error.clientMessage.contains("diagnostic-token"))
    }

    @ParameterizedTest(name = "{0} preserves 500-char bodies without truncation")
    @MethodSource("errorFactories")
    fun `bodies at the 500-character boundary are kept without truncation`(
        createError: (String) -> UpstreamError,
        expectedPrefix: String,
        expectedClientMessage: String,
    ) {
        val body = "upstream-detail-".repeat(31) + "done"
        assertEquals(500, body.length)

        val error = createError(body)

        assertEquals("$expectedPrefix: $body", error.message)
        assertEquals(expectedClientMessage, error.clientMessage)
    }

    @ParameterizedTest(name = "{0} omits {1} body without trailing punctuation")
    @MethodSource("blankBodyCases")
    fun `blank response bodies are omitted without trailing punctuation`(
        createError: (String) -> UpstreamError,
        body: String,
        expectedMessage: String,
        expectedClientMessage: String,
    ) {
        val error = createError(body)

        assertEquals(expectedMessage, error.message)
        assertEquals(expectedClientMessage, error.clientMessage)
    }

    companion object {
        @JvmStatic
        fun errorFactories() =
            listOf(
                Arguments.of(
                    Named.of("LlmProviderError", { body: String -> LlmProviderError(502, body) }),
                    "The LLM provider answered 502",
                    "The LLM provider failed",
                ),
                Arguments.of(
                    Named.of("LlmRateLimitedError", { body: String -> LlmRateLimitedError(body) }),
                    "The LLM provider rate-limited the request",
                    "The LLM provider is temporarily rate limited",
                ),
            )

        @JvmStatic
        fun blankBodyCases(): List<Arguments> {
            val blanks =
                listOf(
                    Named.of("empty", ""),
                    Named.of("spaces", "    "),
                    Named.of("whitespace and newlines", " \r\n\t\n "),
                )
            return errorFactories().flatMap { factory ->
                val args = factory.get()
                blanks.map { blank -> Arguments.of(args[0], blank, args[1], args[2]) }
            }
        }
    }
}
