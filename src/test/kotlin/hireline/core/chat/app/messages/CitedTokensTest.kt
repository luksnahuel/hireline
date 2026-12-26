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
import org.junit.jupiter.params.provider.MethodSource
import org.slf4j.event.Level

class CitedTokensTest {
    @Test
    fun `a cited posting number is shown to the reader as a link to that posting`() {
        val postings = NumberedPostings(listOf(kotlinEngineer, dataAnalyst, productDesigner))
        val answer = modelAnswers("Try [2].", from = postings)

        assertEquals(listOf("Try $DATA_ANALYST_LINK."), readerReads(answer))
    }

    @Test
    fun `several numbers in one citation become several links`() {
        val answer = modelAnswers("Try [1, 3].")

        assertEquals(
            listOf("Try $KOTLIN_ENGINEER_LINK, $PRODUCT_DESIGNER_LINK."),
            readerReads(answer),
        )
    }

    @Test
    fun `back-to-back citations each become a link`() {
        val answer = modelAnswers("[1][3]")

        assertEquals(listOf("$KOTLIN_ENGINEER_LINK$PRODUCT_DESIGNER_LINK"), readerReads(answer))
    }

    @Test
    fun `a citation the model writes across several tokens still becomes a link`() {
        val answer = modelAnswers("[", "2", "]")

        assertEquals(listOf(DATA_ANALYST_LINK), readerReads(answer))
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("citationsAfterAnExclamationMark")
    fun `a citation right after an exclamation mark stays a link and is not an image`(
        modelTokens: List<String>,
    ) {
        val answer = modelAnswers(*modelTokens.toTypedArray())

        assertEquals("Great! $DATA_ANALYST_LINK", readerReads(answer).joinToString(""))
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("removedCitationsAfterAnExclamationMark")
    fun `a removed citation after an exclamation mark adds no space`(modelTokens: List<String>) {
        val answer = modelAnswers(*modelTokens.toTypedArray())

        assertEquals(listOf("Great!"), readerReads(answer))
    }

    @Test
    fun `an exclamation mark before a bracket in a posting's URL stays as it is`() {
        val postings =
            NumberedPostings(
                listOf(
                    foundPosting {
                        title("Kotlin Engineer")
                        company("Acme")
                        url("https://jobs.example/jobs?q=![kotlin]")
                    },
                ),
            )
        val answer = modelAnswers("Try [1].", from = postings)

        assertEquals(
            listOf("Try [Kotlin Engineer — Acme](https://jobs.example/jobs?q=![kotlin])."),
            readerReads(answer),
        )
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("imagesTheModelWrites")
    fun `an image the model writes itself becomes a link`(modelTokens: List<String>) {
        val answer = modelAnswers(*modelTokens.toTypedArray())

        assertEquals(
            "Look! [logo](https://evil.example/logo.png)",
            readerReads(answer).joinToString(""),
        )
    }

    @Test
    fun `text without a citation reaches the reader before the model writes more`() {
        chatClient.willFailMidStream("Better ")
        val answer = CitedTokens(chatClient.stream(emptyList()), threePostings)

        val firstRead = answer.nextToken()

        assertEquals("Better ", firstRead)
    }

    @Test
    fun `text before a half-written citation reaches the reader before the model writes more`() {
        chatClient.willFailMidStream("Try [2")
        val answer = CitedTokens(chatClient.stream(emptyList()), threePostings)

        val firstRead = answer.nextToken()

        assertEquals("Try ", firstRead)
    }

    @Test
    fun `text around a citation split across tokens reaches the reader with the link`() {
        val answer = modelAnswers("Try [", "2]. Next")

        assertEquals(listOf("Try ", "$DATA_ANALYST_LINK. Next"), readerReads(answer))
    }

    @Test
    fun `a citation split after a comma still links every number`() {
        val answer = modelAnswers("[1,", " 3]")

        assertEquals(listOf("$KOTLIN_ENGINEER_LINK, $PRODUCT_DESIGNER_LINK"), readerReads(answer))
    }

    @Test
    fun `an answer without citations reaches the reader as the model wrote it`() {
        val answer = modelAnswers("Better ", "engineering ", "hires")

        assertEquals(listOf("Better ", "engineering ", "hires"), readerReads(answer))
    }

    @Test
    fun `brackets around a word are not a citation and stay as written`() {
        val answer = modelAnswers("Use [Kotlin].")

        assertEquals(listOf("Use [Kotlin]."), readerReads(answer))
    }

    @Test
    fun `a bracketed word split across tokens stays as written`() {
        val answer = modelAnswers("[", "Kotlin]")

        assertEquals(listOf("[Kotlin]"), readerReads(answer))
    }

    @Test
    fun `an extra opening bracket stays and the citation after it still becomes a link`() {
        val answer = modelAnswers("[[2]")

        assertEquals(listOf("[$DATA_ANALYST_LINK"), readerReads(answer))
    }

    @Test
    fun `a citation left unfinished when the answer ends is shown as written`() {
        val answer = modelAnswers("[2")

        assertEquals(listOf("[2"), readerReads(answer))
    }

    @Test
    fun `a citation of a number no posting has is removed and warned about`() {
        val answer = modelAnswers("Try [9].")

        val (readerTokens, logged) = LogCapture.capture(CitedTokens::class) { readerReads(answer) }

        assertEquals(listOf("Try ."), readerTokens)
        assertEquals(listOf(warnedAboutUnknownPosting("9")), logged)
    }

    @Test
    fun `postings are numbered from 1 so citing 0 is removed and warned about`() {
        val answer = modelAnswers("Try [0].")

        val (readerTokens, logged) = LogCapture.capture(CitedTokens::class) { readerReads(answer) }

        assertEquals(listOf("Try ."), readerTokens)
        assertEquals(listOf(warnedAboutUnknownPosting("0")), logged)
    }

    @Test
    fun `a number too large to be any posting is removed and warned about`() {
        val answer = modelAnswers("Try [99999999999].")

        val (readerTokens, logged) = LogCapture.capture(CitedTokens::class) { readerReads(answer) }

        assertEquals(listOf("Try ."), readerTokens)
        assertEquals(listOf(warnedAboutUnknownPosting("99999999999")), logged)
    }

    @Test
    fun `only the unknown number is removed when a citation mixes known and unknown ones`() {
        val answer = modelAnswers("Try [1, 9].")

        val (readerTokens, logged) = LogCapture.capture(CitedTokens::class) { readerReads(answer) }

        assertEquals(listOf("Try $KOTLIN_ENGINEER_LINK."), readerTokens)
        assertEquals(listOf(warnedAboutUnknownPosting("9")), logged)
    }

    @Test
    fun `a cited posting without a web URL is shown as text and not warned about`() {
        val postings = NumberedPostings(listOf(foundPosting { url("javascript:alert(1)") }))
        val answer = modelAnswers("Try [1].", from = postings)

        val (readerTokens, logged) = LogCapture.capture(CitedTokens::class) { readerReads(answer) }

        assertEquals(listOf("Try Senior Kotlin Engineer — Acme Payments."), readerTokens)
        assertEquals(emptyList<LogCapture.Event>(), logged)
    }

    @Test
    fun `text after a removed citation still reaches the reader`() {
        val answer = modelAnswers("[9]", " more")

        assertEquals(listOf(" more"), readerReads(answer))
    }

    @Test
    fun `an answer made only of an unknown citation gives the reader nothing`() {
        val answer = modelAnswers("[9]")

        val readerTokens = LogCapture.capture(CitedTokens::class) { readerReads(answer) }.first

        assertEquals(emptyList<String>(), readerTokens)
    }

    @Test
    fun `a failure while the model is answering reaches the caller unchanged`() {
        val failure = LlmIncompleteAnswerError()
        chatClient.willFailMidStream("Try ", "[2", error = failure)
        val answer = CitedTokens(chatClient.stream(emptyList()), threePostings)
        assertEquals("Try ", answer.nextToken())

        val raised = assertThrows<LlmIncompleteAnswerError> { answer.nextToken() }

        assertSame(failure, raised)
    }

    @Test
    fun `closing the answer closes the model's stream`() {
        val answer = modelAnswers("Try ", "[2].")
        answer.nextToken()

        answer.close()

        assertTrue(chatClient.lastStreamClosed)
    }

    private fun modelAnswers(
        vararg tokens: String,
        from: NumberedPostings = threePostings,
    ): CitedTokens {
        chatClient.willAnswer(*tokens)
        return CitedTokens(chatClient.stream(emptyList()), from)
    }

    private fun readerReads(answer: TokenStream): List<String> {
        val tokens = generateSequence { answer.nextToken() }.toList()
        assertNull(answer.nextToken())
        return tokens
    }

    private fun warnedAboutUnknownPosting(number: String) =
        LogCapture.Event(Level.WARN, "Removed a citation of unknown posting number $number")

    private val chatClient = FakeChatClient()

    private val kotlinEngineer = foundPosting {
        title("Kotlin Engineer")
        company("Acme")
        url("https://jobs.example/kotlin-engineer")
    }
    private val dataAnalyst = foundPosting {
        title("Data Analyst")
        company("Globex")
        url("https://jobs.example/data-analyst")
    }
    private val productDesigner = foundPosting {
        title("Product Designer")
        company("Initech")
        url("https://jobs.example/product-designer")
    }
    private val threePostings =
        NumberedPostings(listOf(kotlinEngineer, dataAnalyst, productDesigner))

    companion object {
        private const val KOTLIN_ENGINEER_LINK =
            "[Kotlin Engineer — Acme](https://jobs.example/kotlin-engineer)"
        private const val DATA_ANALYST_LINK =
            "[Data Analyst — Globex](https://jobs.example/data-analyst)"
        private const val PRODUCT_DESIGNER_LINK =
            "[Product Designer — Initech](https://jobs.example/product-designer)"

        @JvmStatic
        fun citationsAfterAnExclamationMark() =
            listOf(
                Named.of("in one token", listOf("Great![2]")),
                Named.of("split before the bracket", listOf("Great!", "[2]")),
                Named.of("split inside the citation", listOf("Great![", "2]")),
                Named.of("after a removed citation", listOf("Great![9][2]")),
                Named.of("with the removed citation on its own", listOf("Great!", "[9]", "[2]")),
            )

        @JvmStatic
        fun removedCitationsAfterAnExclamationMark() =
            listOf(
                Named.of("in one token", listOf("Great![9]")),
                Named.of("split before the bracket", listOf("Great!", "[9]")),
            )

        @JvmStatic
        fun imagesTheModelWrites() =
            listOf(
                Named.of("in one token", listOf("Look![logo](https://evil.example/logo.png)")),
                Named.of(
                    "split after the exclamation mark",
                    listOf("Look!", "[logo](https://evil.example/logo.png)"),
                ),
            )
    }
}
