package hireline.testsupport.testing

import java.io.BufferedReader
import java.io.InputStream
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import java.nio.charset.StandardCharsets
import java.time.Duration
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals

class HirelineApi(private val baseUrl: String) {
    private val http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()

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

    fun readConversationExpectingError(id: String): HttpError =
        errorOf(request("/conversations/$id").GET())

    fun sendMessage(conversationId: String, text: String): Answer {
        val response =
            http.send(
                messageRequest(conversationId, jsonOf(text)).acceptingEventStream().build(),
                BodyHandlers.ofLines(),
            )
        assertEquals(200, response.statusCode())
        return response.body().use { lines -> answerIn(eventsIn(lines.toList())) }
    }

    fun sendMessageStream(conversationId: String, text: String): StreamResult =
        streamOf(messageRequest(conversationId, jsonOf(text)).acceptingEventStream())

    fun sendMessageExpectingError(conversationId: String, text: String): HttpError =
        errorOf(messageRequest(conversationId, jsonOf(text)).acceptingEventStream())

    fun sendMessageBodyExpectingError(conversationId: String, rawBody: String): HttpError =
        errorOf(messageRequest(conversationId, rawBody).acceptingEventStream())

    fun openMessageStream(conversationId: String, text: String): OpenStream =
        openStreamOf(messageRequest(conversationId, jsonOf(text)).acceptingEventStream())

    fun regenerate(conversationId: String): Answer {
        val response =
            http.send(
                regenerateRequest(conversationId).acceptingEventStream().build(),
                BodyHandlers.ofLines(),
            )
        assertEquals(200, response.statusCode())
        return response.body().use { lines -> answerIn(eventsIn(lines.toList())) }
    }

    fun regenerateStream(conversationId: String): StreamResult =
        streamOf(regenerateRequest(conversationId).acceptingEventStream())

    fun regenerateExpectingError(conversationId: String): HttpError =
        errorOf(regenerateRequest(conversationId).acceptingEventStream())

    fun openRegenerateStream(conversationId: String): OpenStream =
        openStreamOf(regenerateRequest(conversationId).acceptingEventStream())

    fun statusOfSendingWithoutEventStream(conversationId: String, text: String): Int =
        statusOf(messageRequest(conversationId, jsonOf(text)))

    fun statusOfRegeneratingWithoutEventStream(conversationId: String): Int =
        statusOf(regenerateRequest(conversationId))

    fun ingestPostings(category: String = "programming", maxPages: Int = 5): IngestPostingsJson {
        val response =
            http.send(
                ingestRequest(Json.encodeToString(IngestPostingsBodyJson(category, maxPages)))
                    .build(),
                BodyHandlers.ofString(),
            )
        assertEquals(200, response.statusCode())
        return Json.decodeFromString(response.body())
    }

    fun ingestPostingsWithEmptyBody(): IngestPostingsJson {
        val response =
            http.send(
                request("/postings/ingest").POST(BodyPublishers.noBody()).build(),
                BodyHandlers.ofString(),
            )
        assertEquals(200, response.statusCode())
        return Json.decodeFromString(response.body())
    }

    fun ingestPostingsExpectingError(category: String, maxPages: Int): HttpError =
        errorOf(ingestRequest(Json.encodeToString(IngestPostingsBodyJson(category, maxPages))))

    fun ingestPostingsBodyExpectingError(rawBody: String): HttpError =
        errorOf(ingestRequest(rawBody))

    fun listPostings(): List<PostingSummaryJson> {
        val response = http.send(request("/postings").GET().build(), BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        return Json.decodeFromString(response.body())
    }

    fun readPosting(id: String): PostingDetailJson {
        val response = http.send(request("/postings/$id").GET().build(), BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        return Json.decodeFromString(response.body())
    }

    fun readPostingRaw(id: String): String {
        val response = http.send(request("/postings/$id").GET().build(), BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        return response.body()
    }

    fun readPostingExpectingError(id: String): HttpError = errorOf(request("/postings/$id").GET())

    fun searchPostings(question: String): List<PostingMatchJson> {
        val response =
            http.send(request(searchPath(question)).GET().build(), BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        return Json.decodeFromString(response.body())
    }

    fun searchPostingsExpectingError(question: String?): HttpError =
        errorOf(request(searchPath(question)).GET())

    private fun searchPath(question: String?): String {
        if (question == null) return "/postings/search"
        return "/postings/search?question=${URLEncoder.encode(question, StandardCharsets.UTF_8)}"
    }

    private fun streamOf(request: HttpRequest.Builder): StreamResult {
        val response = http.send(request.build(), BodyHandlers.ofLines())
        assertEquals(200, response.statusCode())
        return response.body().use { lines -> streamResultIn(eventsIn(lines.toList())) }
    }

    private fun errorOf(request: HttpRequest.Builder): HttpError {
        val response = http.send(request.build(), BodyHandlers.ofString())
        return HttpError(
            status = response.statusCode(),
            body = response.body(),
            parsed = Json.decodeFromString(response.body()),
        )
    }

    private fun openStreamOf(request: HttpRequest.Builder): OpenStream {
        val response = http.send(request.build(), BodyHandlers.ofInputStream())
        assertEquals(200, response.statusCode())
        return OpenStream(response.body())
    }

    private fun statusOf(request: HttpRequest.Builder): Int =
        http.send(request.build(), BodyHandlers.discarding()).statusCode()

    private fun request(path: String) =
        HttpRequest.newBuilder(URI("$baseUrl$path")).timeout(Duration.ofSeconds(10))

    private fun messageRequest(conversationId: String, body: String) =
        request("/conversations/$conversationId/messages")
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(body))

    private fun regenerateRequest(conversationId: String) =
        request("/conversations/$conversationId/regenerate").POST(BodyPublishers.noBody())

    private fun ingestRequest(body: String) =
        request("/postings/ingest")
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

    private fun streamResultIn(events: List<Event>): StreamResult {
        val tokens = mutableListOf<String>()
        var messageId: String? = null
        var error: ErrorJson? = null
        for (event in events) {
            when (event.name) {
                "token" -> tokens += Json.decodeFromString<TokenJson>(event.data).text
                "done" -> messageId = Json.decodeFromString<DoneJson>(event.data).messageId
                "error" -> error = Json.decodeFromString<ErrorJson>(event.data)
            }
        }
        return StreamResult(tokens, messageId, error)
    }

    class Answer(val tokens: List<String>, val messageId: String)

    class StreamResult(val tokens: List<String>, val messageId: String?, val error: ErrorJson?)

    class HttpError(val status: Int, val body: String, val parsed: ErrorJson)

    class OpenStream(private val body: InputStream) : AutoCloseable {
        private val reader: BufferedReader = body.bufferedReader()

        fun nextToken(): String? {
            var name = ""
            while (true) {
                val line = reader.readLine() ?: return null
                when {
                    line.startsWith("event: ") -> name = line.removePrefix("event: ")
                    line.startsWith("data: ") && name == "token" ->
                        return Json.decodeFromString<TokenJson>(line.removePrefix("data: ")).text
                    line.isEmpty() -> name = ""
                }
            }
        }

        override fun close() = body.close()
    }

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

    @Serializable data class ErrorJson(val error: String, val message: String)

    @Serializable
    data class IngestPostingsJson(
        val fetched: Int,
        val created: Int,
        val updated: Int,
        val unchanged: Int,
        val failed: Int,
    )

    @Serializable
    data class PostingSummaryJson(
        val id: String,
        val source: String,
        val externalId: String,
        val title: String,
        val company: String,
        val publicUrl: String,
        val remote: Boolean,
        val remoteModality: String?,
        val countries: List<String>,
        val lang: String?,
        val seniority: String?,
        val modality: String?,
        val tags: List<String>,
        val minSalary: Int?,
        val maxSalary: Int?,
        val publishedAt: String?,
        val ingestedAt: String,
        val updatedAt: String,
        val chunkCount: Int,
    )

    @Serializable
    data class PostingChunkJson(
        val id: String,
        val chunkIndex: Int,
        val content: String,
        val embeddingModel: String,
        val createdAt: String,
    )

    @Serializable
    data class PostingDetailJson(
        val id: String,
        val source: String,
        val externalId: String,
        val title: String,
        val company: String,
        val publicUrl: String,
        val description: String,
        val remote: Boolean,
        val remoteModality: String?,
        val countries: List<String>,
        val lang: String?,
        val seniority: String?,
        val modality: String?,
        val tags: List<String>,
        val minSalary: Int?,
        val maxSalary: Int?,
        val publishedAt: String?,
        val contentHash: String,
        val ingestedAt: String,
        val updatedAt: String,
        val chunks: List<PostingChunkJson>,
    )

    @Serializable
    data class PostingMatchJson(
        val postingId: String,
        val title: String,
        val company: String,
        val publicUrl: String,
        val remote: Boolean,
        val remoteModality: String?,
        val countries: List<String>,
        val seniority: String?,
        val minSalary: Int?,
        val maxSalary: Int?,
        val excerpt: String,
        val distance: Double,
    )

    @Serializable private class IngestPostingsBodyJson(val category: String, val maxPages: Int)

    @Serializable private class SendMessageJson(val text: String)

    @Serializable private class TokenJson(val text: String)

    @Serializable private class DoneJson(val messageId: String)
}
