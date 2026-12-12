package hireline.platform.llm.chatcompletions

import hireline.platform.llm.ChatClient
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.LlmError
import hireline.platform.llm.LlmProviderError
import hireline.platform.llm.LlmRateLimitedError
import hireline.platform.llm.LlmTimeoutError
import hireline.platform.llm.TokenStream
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.HttpTimeoutException
import java.time.Duration
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class ChatCompletionsClient(private val settings: LlmSettings) : ChatClient, AutoCloseable {
    private val http = HttpClient.newBuilder().connectTimeout(settings.connectTimeout).build()

    override fun stream(messages: List<ChatMessage>): TokenStream {
        val request = requestFor(messages)
        for (wait in settings.retryWaits) {
            try {
                return openStream(request)
            } catch (e: LlmError) {
                if (!isRetryable(e)) throw e
                log.warn(
                    "LLM request failed with {}, retrying in {} ms",
                    e.javaClass.simpleName,
                    wait.toMillis(),
                )
                sleep(wait)
            }
        }
        return openStream(request)
    }

    override fun close() = http.close()

    private fun openStream(request: HttpRequest): TokenStream {
        val response = send(request)
        val status = response.statusCode()
        if (status != HTTP_OK) {
            val body = response.body().use { it.readAllBytes().decodeToString() }
            throw ProviderErrorClassifier.errorFor(status, body)
        }
        return EventStreamTokens(response.body())
    }

    private fun send(request: HttpRequest): HttpResponse<InputStream> =
        try {
            http.send(request, BodyHandlers.ofInputStream())
        } catch (e: HttpTimeoutException) {
            throw LlmTimeoutError(e)
        }

    private fun isRetryable(error: LlmError): Boolean =
        when (error) {
            is LlmTimeoutError,
            is LlmRateLimitedError -> true
            is LlmProviderError -> error.status in SERVER_ERROR_RANGE
            else -> false
        }

    private fun sleep(wait: Duration) {
        val millis = wait.toMillis()
        if (millis > 0) Thread.sleep(millis)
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

    private val log = LoggerFactory.getLogger(ChatCompletionsClient::class.java)

    companion object {
        private const val HTTP_OK = 200
        private val SERVER_ERROR_RANGE = 500..599
    }
}
