package hireline.platform.llm

import hireline.platform.LlmSettings
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.HttpTimeoutException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class ChatCompletionsClient(private val settings: LlmSettings) : ChatClient, AutoCloseable {
    private val http = HttpClient.newBuilder().connectTimeout(settings.connectTimeout).build()

    override fun stream(messages: List<ChatMessage>): TokenStream {
        val response = send(requestFor(messages))
        if (response.statusCode() != 200) {
            val body = response.body().use { it.readAllBytes().decodeToString() }
            throw LlmProviderError(response.statusCode(), body)
        }
        return EventStreamTokens(response.body())
    }

    override fun close() = http.close()

    private fun send(request: HttpRequest): HttpResponse<InputStream> =
        try {
            http.send(request, BodyHandlers.ofInputStream())
        } catch (e: HttpTimeoutException) {
            throw LlmTimeoutError(e)
        }

    private fun requestFor(messages: List<ChatMessage>): HttpRequest {
        val body =
            Request(
                model = settings.model,
                stream = true,
                messages = messages.map { Message(roleOf(it.role), it.content) },
            )
        return HttpRequest.newBuilder(URI("${settings.baseUrl}/chat/completions"))
            .timeout(settings.firstByteTimeout)
            .header("Authorization", "Bearer ${settings.apiKey}")
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(json.encodeToString(body)))
            .build()
    }

    private fun roleOf(role: ChatRoles) =
        when (role) {
            ChatRoles.User -> "user"
            ChatRoles.Assistant -> "assistant"
        }

    private class EventStreamTokens(private val body: InputStream) : TokenStream {
        private val lines = body.bufferedReader().lineSequence().iterator()
        private var ended = false

        override fun nextToken(): String? {
            while (!ended) {
                if (!lines.hasNext()) throw LlmIncompleteAnswerError()
                val data = dataOf(lines.next()) ?: continue
                if (data == END_OF_STREAM) {
                    ended = true
                } else {
                    val token = contentOf(data)
                    if (token != null) return token
                }
            }
            return null
        }

        override fun close() = body.close()

        private fun dataOf(line: String): String? =
            if (line.startsWith("data:")) line.removePrefix("data:").removePrefix(" ") else null

        private fun contentOf(data: String): String? =
            json.decodeFromString<Chunk>(data).choices.firstOrNull()?.delta?.content?.takeIf {
                it.isNotEmpty()
            }
    }

    @Serializable
    private class Request(val model: String, val stream: Boolean, val messages: List<Message>)

    @Serializable private class Message(val role: String, val content: String)

    @Serializable private class Chunk(val choices: List<Choice>)

    @Serializable private class Choice(val delta: Delta)

    @Serializable private class Delta(val content: String? = null)

    private companion object {
        const val END_OF_STREAM = "[DONE]"
        val json = Json { ignoreUnknownKeys = true }
    }
}
