package hireline.platform.embeddings.openai

import hireline.platform.embeddings.Embedding
import hireline.platform.embeddings.EmbeddingsProviderError
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal class EmbeddingsResponseParser(private val expectedDimensions: Int) {
    fun parse(body: String, expectedCount: Int): List<Embedding> {
        val parsed = decode(body)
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

    private fun decode(body: String): EmbeddingsResponse =
        try {
            json.decodeFromString<EmbeddingsResponse>(body)
        } catch (e: SerializationException) {
            throw EmbeddingsProviderError.unusableAnswer("malformed JSON response", e)
        } catch (e: IllegalArgumentException) {
            throw EmbeddingsProviderError.unusableAnswer("malformed JSON response", e)
        }

    private fun toEmbedding(values: List<Float>): Embedding {
        if (values.size != expectedDimensions) {
            throw EmbeddingsProviderError.unusableAnswer(
                "expected $expectedDimensions dimensions, got ${values.size}",
            )
        }
        return try {
            Embedding(values.toFloatArray())
        } catch (e: IllegalArgumentException) {
            throw EmbeddingsProviderError.unusableAnswer(e.message ?: "invalid embedding values", e)
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
    }
}
