package hireline.core.chat.infrastructure

import hireline.core.chat.app.LanguageModel
import hireline.core.chat.domain.Message
import hireline.core.chat.domain.Role
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class ChatCompletionsLanguageModel(
    private val http: HttpClient,
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
) : LanguageModel {
    override fun answer(history: List<Message>, onToken: (String) -> Unit): String {
        val response = http.send(requestFor(history), BodyHandlers.ofLines())
        response.body().use { lines ->
            if (response.statusCode() != 200) {
                val body = lines.toList().joinToString("\n")
                throw ChatCompletionsFailed("answered ${response.statusCode()}: $body")
            }
            return streamAnswer(lines.iterator(), onToken)
        }
    }

    private fun requestFor(history: List<Message>): HttpRequest {
        val messages = history.map { ChatMessage(role = roleOf(it.role), content = it.text) }
        val body = ChatCompletionRequest(model = model, stream = true, messages = messages)
        return HttpRequest.newBuilder(URI("$baseUrl/chat/completions"))
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .POST(
                BodyPublishers.ofString(
                    json.encodeToString(ChatCompletionRequest.serializer(), body),
                ),
            )
            .build()
    }
}

class ChatCompletionsFailed(message: String) : RuntimeException("Chat Completions API $message")

private const val END_OF_STREAM = "[DONE]"

private val json = Json { ignoreUnknownKeys = true }

private fun streamAnswer(lines: Iterator<String>, onToken: (String) -> Unit): String {
    val answer = StringBuilder()
    for (line in lines) {
        val data = dataOf(line) ?: continue
        if (data == END_OF_STREAM) return answer.toString()
        val token = contentOf(data)
        if (!token.isNullOrEmpty()) {
            answer.append(token)
            onToken(token)
        }
    }
    throw ChatCompletionsFailed("stream ended before $END_OF_STREAM")
}

private fun dataOf(line: String): String? =
    if (line.startsWith("data:")) line.removePrefix("data:").removePrefix(" ") else null

private fun contentOf(data: String): String? =
    json
        .decodeFromString(ChatCompletionChunk.serializer(), data)
        .choices
        .firstOrNull()
        ?.delta
        ?.content

private fun roleOf(role: Role) =
    when (role) {
        Role.User -> "user"
        Role.Assistant -> "assistant"
    }

@Serializable
private class ChatCompletionRequest(
    val model: String,
    val stream: Boolean,
    val messages: List<ChatMessage>,
)

@Serializable private class ChatMessage(val role: String, val content: String)

@Serializable private class ChatCompletionChunk(val choices: List<Choice>)

@Serializable private class Choice(val delta: Delta)

@Serializable private class Delta(val content: String? = null)
