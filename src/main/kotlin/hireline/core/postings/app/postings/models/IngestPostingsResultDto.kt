package hireline.core.postings.app.postings.models

import kotlinx.serialization.Serializable

@Serializable
data class IngestPostingsResultDto(
    val fetched: Int,
    val created: Int,
    val updated: Int,
    val unchanged: Int,
    val failed: Int,
)
