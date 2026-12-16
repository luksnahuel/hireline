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
    private val detailsBuilder = PostingDetailsBuilder()
    private var ingestedAt: Instant = PostingExamples.INGESTED_AT
    private var updatedAt: Instant = PostingExamples.INGESTED_AT
    private val chunkConfigurers = mutableListOf<PostingChunkBuilder.() -> Unit>()

    fun id(value: PostingId) = apply { id = value }

    fun source(value: String) = apply { source = value }

    fun externalId(value: String) = apply { externalId = value }

    fun title(value: String) = apply { detailsBuilder.title(value) }

    fun company(value: String) = apply { detailsBuilder.company(value) }

    fun publicUrl(value: String) = apply { detailsBuilder.publicUrl(value) }

    fun description(value: String) = apply { detailsBuilder.description(value) }

    fun remote(value: Boolean) = apply { detailsBuilder.remote(value) }

    fun remoteModality(value: String?) = apply { detailsBuilder.remoteModality(value) }

    fun countries(value: List<String>) = apply { detailsBuilder.countries(value) }

    fun lang(value: String?) = apply { detailsBuilder.lang(value) }

    fun seniority(value: String?) = apply { detailsBuilder.seniority(value) }

    fun modality(value: String?) = apply { detailsBuilder.modality(value) }

    fun tags(value: List<String>) = apply { detailsBuilder.tags(value) }

    fun minSalary(value: Int?) = apply { detailsBuilder.minSalary(value) }

    fun maxSalary(value: Int?) = apply { detailsBuilder.maxSalary(value) }

    fun publishedAt(value: Instant?) = apply { detailsBuilder.publishedAt(value) }

    fun contentHash(value: String) = apply { detailsBuilder.contentHash(value) }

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
                details = detailsBuilder.build(),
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
