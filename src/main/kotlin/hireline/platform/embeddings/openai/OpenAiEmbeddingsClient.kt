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
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class OpenAiEmbeddingsClient(private val settings: EmbeddingSettings) : Embeddings, AutoCloseable {
    private val http = HttpClient.newBuilder().connectTimeout(settings.connectTimeout).build()
    private val retryPolicy = RetryPolicy(settings.retryDelays)
    private val errorClassifier = EmbeddingsErrorClassifier()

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
        return parseEmbeddings(response.body(), expectedCount)
    }

    private fun send(request: HttpRequest): HttpResponse<String> =
        try {
            http.send(request, BodyHandlers.ofString())
        } catch (e: HttpTimeoutException) {
            throw EmbeddingsTimeoutError(e)
        } catch (e: IOException) {
            throw EmbeddingsProviderError.unreachable(e)
        }

    private fun parseEmbeddings(body: String, expectedCount: Int): List<Embedding> {
        val parsed =
            try {
                json.decodeFromString<EmbeddingsResponse>(body)
            } catch (e: SerializationException) {
                throw EmbeddingsProviderError.unusableAnswer("malformed JSON response", e)
            } catch (e: IllegalArgumentException) {
                throw EmbeddingsProviderError.unusableAnswer("malformed JSON response", e)
            }

        val items = parsed.data
        if (items.size != expectedCount) {
            throw EmbeddingsProviderError.unusableAnswer(
                "expected $expectedCount embeddings, got ${items.size}",
            )
        }

        val sorted = items.sortedBy { it.index }
        sorted.forEachIndexed { expectedIndex, item ->
            if (item.index != expectedIndex) {
                throw EmbeddingsProviderError.unusableAnswer(
                    "embedding indices do not cover 0..${expectedCount - 1}",
                )
            }
        }

        return sorted.map { item -> toEmbedding(item.embedding) }
    }

    private fun toEmbedding(values: List<Float>): Embedding {
        if (values.size != settings.expectedDimensions) {
            throw EmbeddingsProviderError.unusableAnswer(
                "expected ${settings.expectedDimensions} dimensions, got ${values.size}",
            )
        }
        return try {
            Embedding(values.toFloatArray())
        } catch (e: IllegalArgumentException) {
            throw EmbeddingsProviderError.unusableAnswer(e.message ?: "invalid embedding values", e)
        }
    }

    private fun requestFor(batch: List<String>): HttpRequest {
        val body = EmbeddingsRequest(settings.model, batch)
        return HttpRequest.newBuilder(URI("${settings.baseUrl}/embeddings"))
            .timeout(settings.requestTimeout)
            .header("Authorization", "Bearer ${settings.apiKey}")
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(json.encodeToString(body)))
            .build()
    }

    companion object {
        private const val HTTP_OK = 200
        private val json = Json { ignoreUnknownKeys = true }
    }
}
