package hireline.core.postings.app.postings.models

import kotlinx.serialization.Serializable

@Serializable
data class PostingMatchDto(
    val postingId: String,
    val title: String,
    val company: String,
    val publicUrl: String,
    val remote: Boolean,
    val remoteModality: String?,
    val countries: List<String>,
    val seniority: String?,
    val minSalary: Int?,
    val maxSalary: Int?,
    val excerpt: String,
    val distance: Double,
)
