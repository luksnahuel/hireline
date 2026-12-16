package hireline.testsupport.core.postings.postings

import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingId
import hireline.testsupport.fixtures.PersistentBuilder
import hireline.testsupport.fixtures.RepositoryProvider
import hireline.testsupport.fixtures.ScenarioBuilder
import java.time.Instant

class PostingBuilder(repositories: RepositoryProvider? = null) :
    PersistentBuilder<Posting>(repositories) {
    private var id: PostingId = PostingId()
    private var source: String = PostingExamples.SOURCE_GETONBOARD
    private var externalId: String = PostingExamples.nextExternalId()
    private var title: String = PostingExamples.titles.one()
    private var company: String = PostingExamples.companies.one()
    private var publicUrl: String = PostingExamples.URL_KOTLIN
    private var description: String = PostingExamples.descriptions.one()
    private var remote: Boolean = true
    private var remoteModality: String? = "fully_remote"
    private var countries: List<String> = listOf("AR", "CL")
    private var lang: String? = "en"
    private var seniority: String? = "senior"
    private var modality: String? = "full_time"
    private var tags: List<String> = listOf("kotlin", "postgresql")
    private var minSalary: Int? = 5500
    private var maxSalary: Int? = 7500
    private var publishedAt: Instant? = PostingExamples.PUBLISHED_AT
    private var contentHash: String = PostingExamples.HASH_V1
    private var ingestedAt: Instant = PostingExamples.INGESTED_AT
    private var updatedAt: Instant = PostingExamples.INGESTED_AT
    private val chunkConfigurers = mutableListOf<PostingChunkBuilder.() -> Unit>()

    fun id(value: PostingId) = apply { id = value }

    fun source(value: String) = apply { source = value }

    fun externalId(value: String) = apply { externalId = value }

    fun title(value: String) = apply { title = value }

    fun company(value: String) = apply { company = value }

    fun publicUrl(value: String) = apply { publicUrl = value }

    fun description(value: String) = apply { description = value }

    fun remote(value: Boolean) = apply { remote = value }

    fun remoteModality(value: String?) = apply { remoteModality = value }

    fun countries(value: List<String>) = apply { countries = value }

    fun lang(value: String?) = apply { lang = value }

    fun seniority(value: String?) = apply { seniority = value }

    fun modality(value: String?) = apply { modality = value }

    fun tags(value: List<String>) = apply { tags = value }

    fun minSalary(value: Int?) = apply { minSalary = value }

    fun maxSalary(value: Int?) = apply { maxSalary = value }

    fun publishedAt(value: Instant?) = apply { publishedAt = value }

    fun contentHash(value: String) = apply { contentHash = value }

    fun ingestedAt(value: Instant) = apply { ingestedAt = value }

    fun updatedAt(value: Instant) = apply { updatedAt = value }

    fun chunk(configure: PostingChunkBuilder.() -> Unit = {}) = apply {
        checkNotNull(repositories) {
            "Cannot configure chunks on an unsaved PostingBuilder; use scenario.posting { ... }"
        }
        chunkConfigurers += configure
    }

    override fun doBuild(): Posting =
        Posting.from(
            Posting.Snapshot(
                id = id,
                source = source,
                externalId = externalId,
                title = title,
                company = company,
                publicUrl = publicUrl,
                description = description,
                remote = remote,
                remoteModality = remoteModality,
                countries = countries,
                lang = lang,
                seniority = seniority,
                modality = modality,
                tags = tags,
                minSalary = minSalary,
                maxSalary = maxSalary,
                publishedAt = publishedAt,
                contentHash = contentHash,
                ingestedAt = ingestedAt,
                updatedAt = updatedAt,
            ),
        )

    override fun doSave(value: Posting) {
        val chunks = chunkConfigurers.mapIndexed { index, configure ->
            PostingChunkBuilder(value.id, defaultChunkIndex = index).apply(configure).build()
        }
        repositories?.postings?.saveWithChunks(value, chunks)
    }
}

fun posting(configure: PostingBuilder.() -> Unit = {}): Posting =
    PostingBuilder().apply(configure).build()

fun ScenarioBuilder.posting(configure: PostingBuilder.() -> Unit = {}): Posting =
    PostingBuilder(repositories).apply(configure).build()
