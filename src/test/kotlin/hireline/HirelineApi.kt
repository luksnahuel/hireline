package hireline

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import java.time.Duration
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals

class HirelineApi(private val baseUrl: String) {
    private val http = HttpClient.newHttpClient()

    fun startConversation(): String {
        val response =
            http.send(
                request("/conversations").POST(BodyPublishers.noBody()).build(),
                BodyHandlers.ofString(),
            )
        assertEquals(201, response.statusCode())
        return Json.decodeFromString<CreatedJson>(response.body()).id
    }

    fun readConversation(id: String): ConversationJson {
        val response =
            http.send(request("/conversations/$id").GET().build(), BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        return Json.decodeFromString(response.body())
    }

    fun sendMessage(conversationId: String, text: String): Answer {
        val response =
            http.send(
                messageRequest(conversationId, jsonOf(text)).acceptingEventStream().build(),
                BodyHandlers.ofLines(),
            )
        assertEquals(200, response.statusCode())
        return response.body().use { lines -> answerIn(eventsIn(lines.toList())) }
    }

    fun statusOfReading(id: String): Int =
        http
            .send(request("/conversations/$id").GET().build(), BodyHandlers.discarding())
            .statusCode()

    fun statusOfSending(conversationId: String, text: String): Int =
        statusOfSendingBody(conversationId, jsonOf(text))

    fun statusOfSendingBody(conversationId: String, body: String): Int =
        statusOf(messageRequest(conversationId, body).acceptingEventStream())

    fun statusOfSendingWithoutEventStream(conversationId: String, text: String): Int =
        statusOf(messageRequest(conversationId, jsonOf(text)))

    private fun statusOf(request: HttpRequest.Builder): Int =
        http.send(request.build(), BodyHandlers.discarding()).statusCode()

    private fun request(path: String) =
        HttpRequest.newBuilder(URI("$baseUrl$path")).timeout(Duration.ofSeconds(10))

    private fun messageRequest(conversationId: String, body: String) =
        request("/conversations/$conversationId/messages")
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(body))

    private fun HttpRequest.Builder.acceptingEventStream() = header("Accept", "text/event-stream")

    private fun jsonOf(text: String) = Json.encodeToString(SendMessageJson(text))

    private fun eventsIn(lines: List<String>): List<Event> {
        val events = mutableListOf<Event>()
        var name = ""
        for (line in lines) {
            when {
                line.startsWith("event: ") -> name = line.removePrefix("event: ")
                line.startsWith("data: ") -> events += Event(name, line.removePrefix("data: "))
                line.isEmpty() -> name = ""
            }
        }
        return events
    }

    private fun answerIn(events: List<Event>): Answer {
        val tokens = events.dropLast(1)
        val done = events.last()
        assertEquals("done", done.name, "the stream ends with a done event")
        assertEquals(List(tokens.size) { "token" }, tokens.map { it.name })
        return Answer(
            tokens = tokens.map { Json.decodeFromString<TokenJson>(it.data).text },
            messageId = Json.decodeFromString<DoneJson>(done.data).messageId,
        )
    }

    class Answer(val tokens: List<String>, val messageId: String)

    private class Event(val name: String, val data: String)

    @Serializable class CreatedJson(val id: String)

    @Serializable data class ConversationJson(val id: String, val messages: List<MessageJson>)

    @Serializable
    data class MessageJson(
        val id: String,
        val role: String,
        val text: String,
        val createdAt: String,
    )

    @Serializable private class SendMessageJson(val text: String)

    @Serializable private class TokenJson(val text: String)

    @Serializable private class DoneJson(val messageId: String)
}
