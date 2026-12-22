package hireline.testsupport.core.postings.postings

import hireline.core.postings.app.postings.FeedPosting
import hireline.core.postings.domain.postings.PostingSection
import hireline.testsupport.fixtures.ScenarioDsl

@ScenarioDsl
class FeedPostingBuilder {
    private var source: String = PostingExamples.SOURCE_GETONBOARD
    private var externalId: String = PostingExamples.nextExternalId()
    private var title: String = PostingExamples.titles.one()
    private var company: String = PostingExamples.companies.one()
    private var publicUrl: String = PostingExamples.URL_KOTLIN
    private var description: String = PostingExamples.descriptions.one()
    private var tags: List<String> = listOf("kotlin", "postgresql")
    private var minSalary: Int? = 5500
    private var contentHash: String = PostingExamples.HASH_V1

    fun source(value: String) = apply { source = value }

    fun externalId(value: String) = apply { externalId = value }

    fun title(value: String) = apply { title = value }

    fun company(value: String) = apply { company = value }

    fun publicUrl(value: String) = apply { publicUrl = value }

    fun description(value: String) = apply { description = value }

    fun tags(value: List<String>) = apply { tags = value }

    fun minSalary(value: Int?) = apply { minSalary = value }

    fun contentHash(value: String) = apply { contentHash = value }

    fun build(): FeedPosting =
        FeedPosting(
            source = source,
            externalId = externalId,
            title = title,
            company = company,
            publicUrl = publicUrl,
            sections = listOf(PostingSection("About", description)),
            remote = true,
            remoteModality = "fully_remote",
            countries = listOf("AR", "CL"),
            lang = "en",
            seniority = "senior",
            modality = "full_time",
            tags = tags,
            minSalary = minSalary,
            maxSalary = 7500,
            publishedAt = PostingExamples.PUBLISHED_AT,
            contentHash = contentHash,
        )
}

fun feedPosting(configure: FeedPostingBuilder.() -> Unit = {}): FeedPosting =
    FeedPostingBuilder().apply(configure).build()
