package hireline.core.postings.domain.postings

import hireline.platform.time.Clock
import java.time.Instant

class Posting
private constructor(
    val id: PostingId,
    val source: String,
    val externalId: String,
    details: PostingDetails,
    val ingestedAt: Instant,
    updatedAt: Instant,
) {
    var details: PostingDetails = details
        private set

    var updatedAt: Instant = updatedAt
        private set

    val title: String
        get() = details.title

    val company: String
        get() = details.company

    val publicUrl: String
        get() = details.publicUrl

    val description: String
        get() = details.description

    val remote: Boolean
        get() = details.remote

    val remoteModality: String?
        get() = details.remoteModality

    val countries: List<String>
        get() = details.countries

    val lang: String?
        get() = details.lang

    val seniority: String?
        get() = details.seniority

    val modality: String?
        get() = details.modality

    val tags: List<String>
        get() = details.tags

    val minSalary: Int?
        get() = details.minSalary

    val maxSalary: Int?
        get() = details.maxSalary

    val publishedAt: Instant?
        get() = details.publishedAt

    val contentHash: String
        get() = details.contentHash

    fun updateFrom(details: PostingDetails): PostingChanges {
        if (details == this.details) return PostingChanges.Unchanged
        val outcome =
            if (details.contentHash != contentHash) {
                PostingChanges.ContentChanged
            } else {
                PostingChanges.MetadataUpdated
            }
        this.details = details
        updatedAt = Clock.now()
        return outcome
    }

    fun validateOwnedChunks(chunks: List<PostingChunk>) {
        val seenIndices = HashSet<Int>(chunks.size)
        for (chunk in chunks) {
            if (chunk.postingId != id) {
                throw InvalidPostingError(
                    "Chunk ${chunk.id} belongs to posting ${chunk.postingId}, not $id",
                )
            }
            if (!seenIndices.add(chunk.chunkIndex)) {
                throw InvalidPostingError(
                    "Duplicate chunk index ${chunk.chunkIndex} for posting $id",
                )
            }
        }
    }

    fun snapshot() =
        Snapshot(
            id = id,
            source = source,
            externalId = externalId,
            details = details,
            ingestedAt = ingestedAt,
            updatedAt = updatedAt,
        )

    override fun equals(other: Any?) = other is Posting && id == other.id

    override fun hashCode() = id.hashCode()

    override fun toString() =
        "Posting(id=$id, source=$source, externalId=$externalId, title=$title, " +
            "company=$company, contentHash=$contentHash)"

    data class Snapshot(
        val id: PostingId,
        val source: String,
        val externalId: String,
        val details: PostingDetails,
        val ingestedAt: Instant,
        val updatedAt: Instant,
    )

    companion object {
        fun create(source: String, externalId: String, details: PostingDetails): Posting {
            requireNonBlank(source, "source")
            requireNonBlank(externalId, "externalId")
            val now = Clock.now()
            return Posting(
                id = PostingId(),
                source = source,
                externalId = externalId,
                details = details,
                ingestedAt = now,
                updatedAt = now,
            )
        }

        fun from(snapshot: Snapshot) =
            Posting(
                id = snapshot.id,
                source = snapshot.source,
                externalId = snapshot.externalId,
                details = snapshot.details,
                ingestedAt = snapshot.ingestedAt,
                updatedAt = snapshot.updatedAt,
            )

        private fun requireNonBlank(value: String, field: String) {
            if (value.isBlank()) {
                throw InvalidPostingError("Posting $field must not be blank")
            }
        }
    }
}
