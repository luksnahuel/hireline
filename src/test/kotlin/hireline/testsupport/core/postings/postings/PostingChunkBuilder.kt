package hireline.testsupport.core.postings.postings

import hireline.core.postings.domain.postings.EmbeddingVector
import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingChunkId
import hireline.core.postings.domain.postings.PostingId
import hireline.testsupport.fixtures.ScenarioDsl
import java.time.Instant

@ScenarioDsl
class PostingChunkBuilder(
    private val postingId: PostingId = PostingId(),
    defaultChunkIndex: Int = 0,
) {
    private var id: PostingChunkId = PostingChunkId()
    private var chunkIndex: Int = defaultChunkIndex
    private var content: String = PostingExamples.chunkContents.one()
    private var embeddingModel: String = PostingExamples.EMBEDDING_MODEL
    private var embedding: EmbeddingVector = PostingExamples.vector1024(defaultChunkIndex + 1)
    private var createdAt: Instant = PostingExamples.INGESTED_AT

    fun id(value: PostingChunkId) = apply { id = value }

    fun chunkIndex(value: Int) = apply { chunkIndex = value }

    fun content(value: String) = apply { content = value }

    fun embeddingModel(value: String) = apply { embeddingModel = value }

    fun embedding(value: EmbeddingVector) = apply { embedding = value }

    fun createdAt(value: Instant) = apply { createdAt = value }

    fun build(): PostingChunk =
        PostingChunk.restore(
            id = id,
            postingId = postingId,
            chunkIndex = chunkIndex,
            content = content,
            embeddingModel = embeddingModel,
            embedding = embedding,
            createdAt = createdAt,
        )
}

fun postingChunk(
    postingId: PostingId = PostingId(),
    configure: PostingChunkBuilder.() -> Unit = {},
): PostingChunk = PostingChunkBuilder(postingId).apply(configure).build()
