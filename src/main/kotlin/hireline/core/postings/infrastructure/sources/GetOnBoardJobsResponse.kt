package hireline.core.postings.infrastructure.sources

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class GetOnBoardJobsResponse(
    val data: List<JobItem> = emptyList(),
    val meta: Meta? = null,
) {
    @Serializable
    internal class JobItem(
        val id: String? = null,
        val attributes: Attributes? = null,
        val links: Links? = null,
    )

    @Serializable
    internal class Attributes(
        val title: String? = null,
        val projects: String? = null,
        @SerialName("description_headline") val descriptionHeadline: String? = null,
        val description: String? = null,
        @SerialName("functions_headline") val functionsHeadline: String? = null,
        val functions: String? = null,
        @SerialName("desirable_headline") val desirableHeadline: String? = null,
        val desirable: String? = null,
        @SerialName("benefits_headline") val benefitsHeadline: String? = null,
        val benefits: String? = null,
        val remote: Boolean? = null,
        @SerialName("remote_modality") val remoteModality: String? = null,
        val countries: List<String>? = null,
        val lang: String? = null,
        @SerialName("min_salary") val minSalary: Int? = null,
        @SerialName("max_salary") val maxSalary: Int? = null,
        @SerialName("published_at") val publishedAt: Long? = null,
        val company: SingleRelation<CompanyAttributes>? = null,
        val seniority: SingleRelation<LocaleAttributes>? = null,
        val modality: SingleRelation<LocaleAttributes>? = null,
        val tags: ManyRelation<TagAttributes>? = null,
    )

    @Serializable internal class Links(@SerialName("public_url") val publicUrl: String? = null)

    @Serializable internal class Meta(@SerialName("total_pages") val totalPages: Int? = null)

    @Serializable internal class SingleRelation<T>(val data: Resource<T>? = null)

    @Serializable internal class ManyRelation<T>(val data: List<Resource<T>> = emptyList())

    @Serializable internal class Resource<T>(val id: String? = null, val attributes: T? = null)

    @Serializable internal class CompanyAttributes(val name: String? = null)

    @Serializable
    internal class LocaleAttributes(
        val name: String? = null,
        @SerialName("locale_key") val localeKey: String? = null,
    )

    @Serializable internal class TagAttributes(val name: String? = null)
}
