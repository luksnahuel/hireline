package hireline.core.postings.domain.postings

import hireline.platform.time.Clock
import java.time.Instant

class PostingChunk
private constructor(
    val id: PostingChunkId,
    val postingId: PostingId,
    val chunkIndex: Int,
    val content: String,
    val embeddingModel: String,
    val embedding: EmbeddingVector,
    val createdAt: Instant,
) {
    init {
        if (chunkIndex < 0) {
            throw InvalidPostingError("Posting chunk index must not be negative: $chunkIndex")
        }
        if (content.isBlank()) {
            throw InvalidPostingError("Posting chunk content must not be blank")
        }
        if (embeddingModel.isBlank()) {
            throw InvalidPostingError("Posting chunk embedding model must not be blank")
        }
    }

    override fun equals(other: Any?) =
        other is PostingChunk &&
            id == other.id &&
            postingId == other.postingId &&
            chunkIndex == other.chunkIndex &&
            content == other.content &&
            embeddingModel == other.embeddingModel &&
            embedding == other.embedding &&
            createdAt == other.createdAt

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + postingId.hashCode()
        result = 31 * result + chunkIndex
        result = 31 * result + content.hashCode()
        result = 31 * result + embeddingModel.hashCode()
        result = 31 * result + embedding.hashCode()
        result = 31 * result + createdAt.hashCode()
        return result
    }

    override fun toString() =
        "PostingChunk(id=$id, postingId=$postingId, chunkIndex=$chunkIndex, " +
            "contentLength=${content.length}, embeddingModel=$embeddingModel, " +
            "embedding=$embedding, createdAt=$createdAt)"

    companion object {
        fun create(
            postingId: PostingId,
            chunkIndex: Int,
            content: String,
            embeddingModel: String,
            embedding: EmbeddingVector,
        ) =
            PostingChunk(
                id = PostingChunkId(),
                postingId = postingId,
                chunkIndex = chunkIndex,
                content = content,
                embeddingModel = embeddingModel,
                embedding = embedding,
                createdAt = Clock.now(),
            )

        fun restore(
            id: PostingChunkId,
            postingId: PostingId,
            chunkIndex: Int,
            content: String,
            embeddingModel: String,
            embedding: EmbeddingVector,
            createdAt: Instant,
        ) = PostingChunk(id, postingId, chunkIndex, content, embeddingModel, embedding, createdAt)
    }
}
