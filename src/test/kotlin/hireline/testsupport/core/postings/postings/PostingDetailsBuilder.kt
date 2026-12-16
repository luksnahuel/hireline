package hireline.testsupport.core.postings.postings

import hireline.core.postings.domain.postings.PostingDetails
import hireline.testsupport.fixtures.ScenarioDsl
import java.time.Instant

@ScenarioDsl
class PostingDetailsBuilder {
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

    fun build(): PostingDetails =
        PostingDetails(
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
        )
}

fun postingDetails(configure: PostingDetailsBuilder.() -> Unit = {}): PostingDetails =
    PostingDetailsBuilder().apply(configure).build()
