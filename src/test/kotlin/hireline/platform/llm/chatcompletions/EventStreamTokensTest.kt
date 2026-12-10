package hireline.platform.llm.chatcompletions

import hireline.platform.llm.LlmIncompleteAnswerError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class EventStreamTokensTest {
    @Test
    fun `reads tokens until the end-of-stream marker`() {
        val stream =
            EventStreamTokens(
                sse(
                    """{"choices":[{"delta":{"role":"assistant","content":""}}]}""",
                    """{"choices":[{"delta":{"content":"Hello"}}]}""",
                    """{"choices":[{"delta":{"content":"!"}}]}""",
                    "[DONE]",
                ),
            )

        val tokens = stream.use { generateSequence { it.nextToken() }.toList() }

        assertEquals(listOf("Hello", "!"), tokens)
    }

    @Test
    fun `fails when the stream ends before the end-of-stream marker`() {
        val stream = EventStreamTokens(sse("""{"choices":[{"delta":{"content":"Hello"}}]}"""))

        assertThrows<LlmIncompleteAnswerError> {
            stream.use {
                it.nextToken()
                it.nextToken()
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("emptyAnswers")
    fun `fails when the completed answer has no non-blank text`(events: List<String>) {
        val stream = EventStreamTokens(sse(*events.toTypedArray()))

        assertThrows<LlmIncompleteAnswerError> {
            stream.use { while (it.nextToken() != null) {} }
        }
    }

    private fun sse(vararg payloads: String) =
        payloads
            .joinToString(separator = "\n\n", postfix = "\n\n") { "data: $it" }
            .byteInputStream()

    companion object {
        @JvmStatic
        fun emptyAnswers() =
            listOf(
                Named.of("no content chunks", listOf("[DONE]")),
                Named.of(
                    "only empty content",
                    listOf("""{"choices":[{"delta":{"content":""}}]}""", "[DONE]"),
                ),
                Named.of(
                    "only whitespace",
                    listOf("""{"choices":[{"delta":{"content":"   "}}]}""", "[DONE]"),
                ),
            )
    }
}
