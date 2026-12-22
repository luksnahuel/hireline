package hireline.core.chat.app.messages

import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.TokenStream
import hireline.testsupport.core.chat.messages.foundPosting
import hireline.testsupport.platform.llm.FakeChatClient
import hireline.testsupport.testing.LogCapture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.slf4j.event.Level

class CitedTokensTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("citedAnswers")
    fun `citations are replaced with links while the answer streams`(
        modelTokens: List<String>,
        readerTokens: List<String>,
    ) {
        val cited = citedTokens(*modelTokens.toTypedArray())

        val tokens = drain(cited)

        assertEquals(readerTokens, tokens)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unknownNumbers")
    fun `a citation of an unknown number is removed and warned about once`(
        modelToken: String,
        readerToken: String,
        unknownNumber: String,
    ) {
        val cited = citedTokens(modelToken)

        val (tokens, events) = LogCapture.capture(CitedTokens::class) { drain(cited) }

        assertEquals(listOf(readerToken), tokens)
        assertEquals(
            listOf(
                LogCapture.Event(
                    Level.WARN,
                    "Removed a citation of unknown posting number $unknownNumber",
                ),
            ),
            events,
        )
    }

    @Test
    fun `a stream failing midway raises the same error to the caller`() {
        val failure = LlmIncompleteAnswerError()
        chatClient.willFailMidStream("Try ", "[2", error = failure)
        val cited = CitedTokens(chatClient.stream(emptyList()), fivePostings)
        assertEquals("Try ", cited.nextToken())

        val error = assertThrows<LlmIncompleteAnswerError> { cited.nextToken() }

        assertSame(failure, error)
    }

    @Test
    fun `closing closes the wrapped stream`() {
        val cited = citedTokens("Try ", "[2].")
        cited.nextToken()

        cited.close()

        assertTrue(chatClient.lastStreamClosed)
    }

    private fun citedTokens(vararg modelTokens: String): CitedTokens {
        chatClient.willAnswer(*modelTokens)
        return CitedTokens(chatClient.stream(emptyList()), fivePostings)
    }

    private fun drain(stream: TokenStream): List<String> {
        val tokens = generateSequence { stream.nextToken() }.toList()
        assertNull(stream.nextToken())
        return tokens
    }

    private val chatClient = FakeChatClient()
    private val fivePostings =
        NumberedPostings(
            (1..5).map { number ->
                foundPosting {
                    title("Role $number")
                    company("Company $number")
                    url("https://jobs.example/$number")
                }
            },
        )

    companion object {
        private const val LINK_1 = "[Role 1 — Company 1](https://jobs.example/1)"
        private const val LINK_2 = "[Role 2 — Company 2](https://jobs.example/2)"
        private const val LINK_3 = "[Role 3 — Company 3](https://jobs.example/3)"

        @JvmStatic
        fun citedAnswers() =
            listOf(
                answer("one citation in one token", listOf("Try [2]."), listOf("Try $LINK_2.")),
                answer("a citation split in three tokens", listOf("[", "2", "]"), listOf(LINK_2)),
                answer(
                    "text around a split citation",
                    listOf("Try [", "2]. Next"),
                    listOf("Try ", "$LINK_2. Next"),
                ),
                answer("adjacent citations", listOf("[1][3]"), listOf("$LINK_1$LINK_3")),
                answer("several numbers", listOf("[1, 3]"), listOf("$LINK_1, $LINK_3")),
                answer(
                    "several numbers split after the comma",
                    listOf("[1,", " 3]"),
                    listOf("$LINK_1, $LINK_3"),
                ),
                answer("a bracketed word", listOf("Use [Kotlin]."), listOf("Use [Kotlin].")),
                answer("a split bracketed word", listOf("[", "Kotlin]"), listOf("[Kotlin]")),
                answer("a doubled bracket", listOf("[[2]"), listOf("[$LINK_2")),
                answer("an unfinished citation at the end", listOf("[2"), listOf("[2")),
                answer(
                    "a removed citation before more text",
                    listOf("[9]", " more"),
                    listOf(" more"),
                ),
                answer("only a removed citation", listOf("[9]"), emptyList()),
                answer(
                    "no brackets",
                    listOf("Better ", "engineering ", "hires"),
                    listOf("Better ", "engineering ", "hires"),
                ),
            )

        @JvmStatic
        fun unknownNumbers() =
            listOf(
                Arguments.of("Try [9].", "Try .", "9"),
                Arguments.of("Try [0].", "Try .", "0"),
                Arguments.of("Try [1, 9].", "Try $LINK_1.", "9"),
                Arguments.of("Try [99999999999].", "Try .", "99999999999"),
            )

        private fun answer(name: String, modelTokens: List<String>, readerTokens: List<String>) =
            Arguments.of(Named.of(name, modelTokens), readerTokens)
    }
}
