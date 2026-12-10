package hireline

import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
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

    private fun aConversationWhere(vararg exchanges: Exchange): String {
        val id = api.startConversation()
        for (exchange in exchanges) {
            provider.willAnswer(exchange.answer)
            api.sendMessage(id, exchange.message)
        }
        return id
    }

    private fun iSent(message: String, theAssistantAnswered: String) =
        Exchange(message, theAssistantAnswered)

    private class Exchange(val message: String, val answer: String)

    companion object {
        @JvmStatic
        fun requestsToAConversation() =
            listOf(
                Named.of("Reading", { api: HirelineApi, id: String -> api.statusOfReading(id) }),
                Named.of(
                    "Sending to",
                    { api: HirelineApi, id: String -> api.statusOfSending(id, "Hi") },
                ),
            )
    }
}
