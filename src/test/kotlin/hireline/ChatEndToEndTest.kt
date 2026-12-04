package hireline

import hireline.platform.DatabaseSettings
import hireline.platform.HttpSettings
import hireline.platform.LlmSettings
import hireline.platform.Settings
import io.javalin.Javalin
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

@Timeout(60)
class ChatEndToEndTest {
    @Test
    fun `starting a conversation creates it with no messages`() {
        val id = api.startConversation()

        assertEquals(ConversationJson(id, messages = emptyList()), api.readConversation(id))
    }

    @Test
    fun `sending a message streams the answer back token by token, and stores both messages`() {
        val id = api.startConversation()
        provider.willAnswer("Hello", " there", "!")

        val tokens = api.sendMessage(id, "Hi")

        assertEquals(listOf("Hello", " there", "!"), tokens)
        assertEquals(
            listOf(MessageJson("user", "Hi"), MessageJson("assistant", "Hello there!")),
            api.readConversation(id).messages,
        )
    }

    @Test
    fun `reading a conversation returns its messages in order, with their roles`() {
        val id = api.startConversation()
        provider.willAnswer("Hello!")
        api.sendMessage(id, "Hi")
        provider.willAnswer("Fine, thanks.")
        api.sendMessage(id, "How are you?")

        val conversation = api.readConversation(id)

        assertEquals(
            listOf(
                MessageJson("user", "Hi"),
                MessageJson("assistant", "Hello!"),
                MessageJson("user", "How are you?"),
                MessageJson("assistant", "Fine, thanks."),
            ),
            conversation.messages,
        )
    }

    @Test
    fun `the second message in a conversation sends the full history to the provider`() {
        val id = api.startConversation()
        provider.willAnswer("Hello!")
        api.sendMessage(id, "Hi")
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
        request: (String) -> Int,
    ) {
        val missingId = UUID.randomUUID().toString()

        val status = request(missingId)

        assertEquals(404, status)
    }

    companion object {
        private val postgres = pgvectorContainer()
        private val provider = FakeLlmProvider()
        private lateinit var app: Javalin
        private lateinit var api: HirelineApi

        @JvmStatic
        fun requestsToAConversation() =
            listOf(
                Named.of("Reading", { id: String -> api.statusOfReading(id) }),
                Named.of("Sending to", { id: String -> api.statusOfSending(id, "Hi") }),
            )

        @JvmStatic
        @BeforeAll
        fun startHireline() {
            postgres.start()
            provider.start()
            app =
                start(
                    Settings(
                        DatabaseSettings(postgres.jdbcUrl, postgres.username, postgres.password),
                        HttpSettings(port = 0),
                        LlmSettings(provider.baseUrl, FakeLlmProvider.API_KEY, "fake-model"),
                    ),
                    Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC),
                )
            api = HirelineApi("http://localhost:${app.port()}")
        }

        @JvmStatic
        @AfterAll
        fun stopHireline() {
            app.stop()
            provider.stop()
            postgres.stop()
        }
    }
}

private class HirelineApi(private val baseUrl: String) {
    private val http = HttpClient.newHttpClient()

    fun startConversation(): String {
        val response =
            http.send(
                request("/conversations").POST(BodyPublishers.noBody()).build(),
                BodyHandlers.ofString(),
            )
        assertEquals(201, response.statusCode())
        return responseJson.decodeFromString<StartedConversationJson>(response.body()).id
    }

    fun readConversation(id: String): ConversationJson {
        val response =
            http.send(request("/conversations/$id").GET().build(), BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        return responseJson.decodeFromString(response.body())
    }

    fun sendMessage(conversationId: String, text: String): List<String> {
        val response = http.send(messageRequest(conversationId, text), BodyHandlers.ofLines())
        assertEquals(200, response.statusCode())
        return response.body().use { lines -> tokensIn(lines.toList()) }
    }

    fun statusOfReading(id: String): Int =
        http
            .send(request("/conversations/$id").GET().build(), BodyHandlers.discarding())
            .statusCode()

    fun statusOfSending(id: String, text: String): Int =
        http.send(messageRequest(id, text), BodyHandlers.discarding()).statusCode()

    private fun request(path: String) =
        HttpRequest.newBuilder(URI("$baseUrl$path")).timeout(Duration.ofSeconds(10))

    private fun messageRequest(conversationId: String, text: String) =
        request("/conversations/$conversationId/messages")
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(Json.encodeToString(SendMessageJson(text))))
            .build()

    private fun tokensIn(lines: List<String>): List<String> {
        var event = ""
        val tokens = mutableListOf<String>()
        for (line in lines) {
            when {
                line.startsWith("event: ") -> event = line.removePrefix("event: ")
                line.startsWith("data: ") && event == "token" ->
                    tokens +=
                        responseJson.decodeFromString<TokenJson>(line.removePrefix("data: ")).text
                line.isEmpty() -> event = ""
            }
        }
        return tokens
    }
}

@Serializable private class StartedConversationJson(val id: String)

@Serializable private data class ConversationJson(val id: String, val messages: List<MessageJson>)

@Serializable private data class MessageJson(val role: String, val text: String)

@Serializable private class SendMessageJson(val text: String)

@Serializable private class TokenJson(val text: String)

private val responseJson = Json { ignoreUnknownKeys = true }
