package hireline.platform.embeddings.openai

import hireline.platform.embeddings.Embedding
import hireline.platform.embeddings.Embeddings
import hireline.platform.embeddings.EmbeddingsProviderError
import hireline.platform.embeddings.EmbeddingsResult
import hireline.platform.embeddings.EmbeddingsTimeoutError
import hireline.platform.upstream.RetryPolicy
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.HttpTimeoutException
import kotlinx.serialization.json.Json

class OpenAiEmbeddingsClient(private val settings: EmbeddingSettings) : Embeddings, AutoCloseable {
    private val http = HttpClient.newBuilder().connectTimeout(settings.connectTimeout).build()
    private val endpoint = URI("${settings.baseUrl}/embeddings")
    private val retryPolicy = RetryPolicy(settings.retryDelays)
    private val errorClassifier = EmbeddingsErrorClassifier()
    private val responseParser = EmbeddingsResponseParser(settings.expectedDimensions)

    override fun embed(texts: List<String>): EmbeddingsResult {
        if (texts.isEmpty()) return EmbeddingsResult(settings.model, emptyList())
        val embeddings = texts.chunked(settings.batchSize).flatMap(::embedBatch)
        return EmbeddingsResult(settings.model, embeddings)
    }

    override fun close() = http.close()

    private fun embedBatch(batch: List<String>): List<Embedding> {
        val request = requestFor(batch)
        return retryPolicy.execute { sendAndParse(request, batch.size) }
    }

    private fun sendAndParse(request: HttpRequest, expectedCount: Int): List<Embedding> {
        val response = send(request)
        val status = response.statusCode()
        if (status != HTTP_OK) {
            throw errorClassifier.errorFor(status, response.body())
        }
        return responseParser.parse(response.body(), expectedCount)
    }

    private fun send(request: HttpRequest): HttpResponse<String> =
        try {
            http.send(request, BodyHandlers.ofString())
        } catch (e: HttpTimeoutException) {
            throw EmbeddingsTimeoutError(e)
        } catch (e: IOException) {
            throw EmbeddingsProviderError.unreachable(e)
        }

    private fun requestFor(batch: List<String>): HttpRequest {
        val body = EmbeddingsRequest(settings.model, batch)
        return HttpRequest.newBuilder(endpoint)
            .timeout(settings.requestTimeout)
            .header("Authorization", "Bearer ${settings.apiKey}")
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(Json.encodeToString(body)))
            .build()
    }

    companion object {
        private const val HTTP_OK = 200
    }
}
