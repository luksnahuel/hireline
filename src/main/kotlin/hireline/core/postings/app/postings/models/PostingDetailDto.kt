package hireline.core.postings.app.postings.models

import kotlinx.serialization.Serializable

@Serializable
data class PostingDetailDto(
    val id: String,
    val source: String,
    val externalId: String,
    val title: String,
    val company: String,
    val publicUrl: String,
    val description: String,
    val remote: Boolean,
    val remoteModality: String?,
    val countries: List<String>,
    val lang: String?,
    val seniority: String?,
    val modality: String?,
    val tags: List<String>,
    val minSalary: Int?,
    val maxSalary: Int?,
    val publishedAt: String?,
    val contentHash: String,
    val ingestedAt: String,
    val updatedAt: String,
    val chunks: List<PostingChunkDto>,
)
