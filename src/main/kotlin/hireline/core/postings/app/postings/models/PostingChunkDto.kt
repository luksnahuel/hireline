package hireline.core.postings.app.postings.models

import kotlinx.serialization.Serializable

@Serializable
data class PostingChunkDto(
    val id: String,
    val chunkIndex: Int,
    val content: String,
    val embeddingModel: String,
    val createdAt: String,
)
