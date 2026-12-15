package hireline.core.postings.domain.postings

import hireline.platform.time.Clock
import java.time.Instant

class Posting
private constructor(
    val id: PostingId,
    val source: String,
    val externalId: String,
    title: String,
    company: String,
    publicUrl: String,
    description: String,
    remote: Boolean,
    remoteModality: String?,
    countries: List<String>,
    lang: String?,
    seniority: String?,
    modality: String?,
    tags: List<String>,
    minSalary: Int?,
    maxSalary: Int?,
    publishedAt: Instant?,
    contentHash: String,
    val ingestedAt: Instant,
    updatedAt: Instant,
) {
    var title: String = title
        private set

    var company: String = company
        private set

    var publicUrl: String = publicUrl
        private set

    var description: String = description
        private set

    var remote: Boolean = remote
        private set

    var remoteModality: String? = remoteModality
        private set

    var countries: List<String> = countries.toList()
        private set

    var lang: String? = lang
        private set

    var seniority: String? = seniority
        private set

    var modality: String? = modality
        private set

    var tags: List<String> = tags.toList()
        private set

    var minSalary: Int? = minSalary
        private set

    var maxSalary: Int? = maxSalary
        private set

    var publishedAt: Instant? = publishedAt
        private set

    var contentHash: String = contentHash
        private set

    var updatedAt: Instant = updatedAt
        private set

    fun updateFrom(fetched: Posting): Boolean {
        if (fetched.source != source || fetched.externalId != externalId) {
            throw InvalidPostingError(
                "Cannot update posting ($source, $externalId) from (${fetched.source}, ${fetched.externalId})",
            )
        }
        val contentChanged = fetched.contentHash != contentHash
        title = fetched.title
        company = fetched.company
        publicUrl = fetched.publicUrl
        description = fetched.description
        remote = fetched.remote
        remoteModality = fetched.remoteModality
        countries = fetched.countries.toList()
        lang = fetched.lang
        seniority = fetched.seniority
        modality = fetched.modality
        tags = fetched.tags.toList()
        minSalary = fetched.minSalary
        maxSalary = fetched.maxSalary
        publishedAt = fetched.publishedAt
        contentHash = fetched.contentHash
        updatedAt = Clock.now()
        return contentChanged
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
            title = title,
            company = company,
            publicUrl = publicUrl,
            description = description,
            remote = remote,
            remoteModality = remoteModality,
            countries = countries.toList(),
            lang = lang,
            seniority = seniority,
            modality = modality,
            tags = tags.toList(),
            minSalary = minSalary,
            maxSalary = maxSalary,
            publishedAt = publishedAt,
            contentHash = contentHash,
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
        val publishedAt: Instant?,
        val contentHash: String,
        val ingestedAt: Instant,
        val updatedAt: Instant,
    )

    companion object {
        fun create(
            source: String,
            externalId: String,
            title: String,
            company: String,
            publicUrl: String,
            description: String,
            remote: Boolean,
            remoteModality: String? = null,
            countries: List<String> = emptyList(),
            lang: String? = null,
            seniority: String? = null,
            modality: String? = null,
            tags: List<String> = emptyList(),
            minSalary: Int? = null,
            maxSalary: Int? = null,
            publishedAt: Instant? = null,
            contentHash: String,
        ): Posting {
            requireNonBlank(source, "source")
            requireNonBlank(externalId, "externalId")
            requireNonBlank(title, "title")
            requireNonBlank(company, "company")
            requireNonBlank(publicUrl, "publicUrl")
            requireNonBlank(description, "description")
            requireNonBlank(contentHash, "contentHash")
            val now = Clock.now()
            return Posting(
                id = PostingId(),
                source = source,
                externalId = externalId,
                title = title,
                company = company,
                publicUrl = publicUrl,
                description = description,
                remote = remote,
                remoteModality = remoteModality,
                countries = countries.toList(),
                lang = lang,
                seniority = seniority,
                modality = modality,
                tags = tags.toList(),
                minSalary = minSalary,
                maxSalary = maxSalary,
                publishedAt = publishedAt,
                contentHash = contentHash,
                ingestedAt = now,
                updatedAt = now,
            )
        }

        fun from(snapshot: Snapshot) =
            Posting(
                id = snapshot.id,
                source = snapshot.source,
                externalId = snapshot.externalId,
                title = snapshot.title,
                company = snapshot.company,
                publicUrl = snapshot.publicUrl,
                description = snapshot.description,
                remote = snapshot.remote,
                remoteModality = snapshot.remoteModality,
                countries = snapshot.countries,
                lang = snapshot.lang,
                seniority = snapshot.seniority,
                modality = snapshot.modality,
                tags = snapshot.tags,
                minSalary = snapshot.minSalary,
                maxSalary = snapshot.maxSalary,
                publishedAt = snapshot.publishedAt,
                contentHash = snapshot.contentHash,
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
