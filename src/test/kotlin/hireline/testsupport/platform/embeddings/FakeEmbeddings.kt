package hireline.testsupport.platform.embeddings

import hireline.platform.embeddings.Embedding
import hireline.platform.embeddings.Embeddings
import hireline.platform.embeddings.EmbeddingsResult
import hireline.platform.errors.UpstreamError

class FakeEmbeddings(private val model: String = DEFAULT_MODEL) : Embeddings {
    private val responses = ArrayDeque<(List<String>) -> EmbeddingsResult>()
    private val recordedBatches = mutableListOf<List<String>>()

    val batches: List<List<String>>
        get() = recordedBatches.toList()

    val lastBatch: List<String>
        get() = recordedBatches.last()

    fun willReturn(embeddings: List<Embedding>, model: String = this.model) {
        responses.addLast { EmbeddingsResult(model, embeddings) }
    }

    fun willReturnForEachInput(dimensions: Int = DEFAULT_DIMENSIONS, model: String = this.model) {
        responses.addLast { texts ->
            val embeddings = texts.mapIndexed { index, text ->
                Embedding(
                    FloatArray(dimensions) { dim ->
                        ((index + 1) * 0.01f + (dim + 1) * 0.0001f + (text.length % 7) * 0.001f)
                    },
                )
            }
            EmbeddingsResult(model, embeddings)
        }
    }

    fun willFail(error: UpstreamError) {
        responses.addLast { throw error }
    }

    fun reset() {
        responses.clear()
        recordedBatches.clear()
    }

    override fun embed(texts: List<String>): EmbeddingsResult {
        if (texts.isEmpty()) return EmbeddingsResult(model, emptyList())
        recordedBatches += texts
        val next =
            responses.removeFirstOrNull()
                ?: throw IllegalStateException("No response staged in FakeEmbeddings")
        return next(texts)
    }

    companion object {
        const val DEFAULT_MODEL = "hireline-test-embeddings"
        const val DEFAULT_DIMENSIONS = 1024
    }
}
