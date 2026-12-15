package hireline.platform.llm.chatcompletions

import hireline.platform.llm.ChatClient
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.LlmTimeoutError
import hireline.platform.llm.TokenStream
import hireline.platform.upstream.RetryPolicy
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.HttpTimeoutException
import kotlinx.serialization.json.Json

class ChatCompletionsClient(private val settings: LlmSettings) : ChatClient, AutoCloseable {
    private val http = HttpClient.newBuilder().connectTimeout(settings.connectTimeout).build()
    private val retryPolicy = RetryPolicy(settings.retryWaits)
    private val errorClassifier = ProviderErrorClassifier()

    override fun stream(messages: List<ChatMessage>): TokenStream {
        val request = requestFor(messages)
        return retryPolicy.execute { openStream(request) }
    }

    override fun close() = http.close()

    private fun openStream(request: HttpRequest): TokenStream {
        val response = send(request)
        val status = response.statusCode()
        if (status != HTTP_OK) {
            val body = response.body().use { it.readAllBytes().decodeToString() }
            throw errorClassifier.errorFor(status, body)
        }
        return EventStreamTokens(response.body())
    }

    private fun send(request: HttpRequest): HttpResponse<InputStream> =
        try {
            http.send(request, BodyHandlers.ofInputStream())
        } catch (e: HttpTimeoutException) {
            throw LlmTimeoutError(e)
        }

    private fun requestFor(messages: List<ChatMessage>): HttpRequest {
        val body = ChatCompletionRequest(settings.model, messages)
        return HttpRequest.newBuilder(URI("${settings.baseUrl}/chat/completions"))
            .timeout(settings.firstByteTimeout)
            .header("Authorization", "Bearer ${settings.apiKey}")
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(Json.encodeToString(body)))
            .build()
    }

    companion object {
        private const val HTTP_OK = 200
    }
}
