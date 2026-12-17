package hireline.core.postings.infrastructure.sources

import hireline.core.postings.app.postings.FeedPosting
import hireline.platform.errors.UpstreamError
import java.time.Instant
import kotlinx.serialization.json.Json

internal class GetOnBoardResponseParser(
    private val htmlToSections: HtmlToSections = HtmlToSections(),
    private val contentHash: PostingContentHash = PostingContentHash(),
) {
    fun parse(body: String): GetOnBoardPage {
        val response = decode(body)
        val postings = response.data.map(::toFeedPosting)
        val totalPages = response.meta?.totalPages ?: if (postings.isEmpty()) 0 else Int.MAX_VALUE
        return GetOnBoardPage(postings = postings, totalPages = totalPages)
    }

    private fun decode(body: String): GetOnBoardJobsResponse =
        try {
            json.decodeFromString(GetOnBoardJobsResponse.serializer(), body)
        } catch (e: IllegalArgumentException) {
            throw UpstreamError(
                clientMessage = CLIENT_MESSAGE,
                message = "Get on Board sent a malformed JSON response: ${e.message}",
                cause = e,
                isRetryable = false,
            )
        }

    private fun toFeedPosting(item: GetOnBoardJobsResponse.JobItem): FeedPosting {
        val attributes = item.attributes
        val title = attributes?.title?.trim().orEmpty()
        val company = attributes?.company?.data?.attributes?.name?.trim().orEmpty()
        val sections =
            htmlToSections.extract(
                listOf(
                    PROJECTS_HEADING to attributes?.projects,
                    attributes?.descriptionHeadline to attributes?.description,
                    attributes?.functionsHeadline to attributes?.functions,
                    attributes?.desirableHeadline to attributes?.desirable,
                    attributes?.benefitsHeadline to attributes?.benefits,
                ),
            )
        return FeedPosting(
            source = SOURCE_NAME,
            externalId = item.id?.trim().orEmpty(),
            title = title,
            company = company,
            publicUrl = item.links?.publicUrl?.trim().orEmpty(),
            sections = sections,
            remote = attributes?.remote ?: false,
            remoteModality = nonBlankOrNull(attributes?.remoteModality),
            countries = attributes?.countries.orEmpty().mapNotNull(::nonBlankOrNull),
            lang = nonBlankOrNull(attributes?.lang)?.takeUnless { it == LANG_NOT_SPECIFIED },
            seniority = localeOrNameOf(attributes?.seniority),
            modality = localeOrNameOf(attributes?.modality),
            tags = tagsOf(attributes?.tags),
            minSalary = attributes?.minSalary,
            maxSalary = attributes?.maxSalary,
            publishedAt = attributes?.publishedAt?.let(Instant::ofEpochSecond),
            contentHash = contentHash.compute(title, company, sections),
        )
    }

    private fun localeOrNameOf(
        relation: GetOnBoardJobsResponse.SingleRelation<GetOnBoardJobsResponse.LocaleAttributes>?,
    ): String? {
        val attrs = relation?.data?.attributes ?: return null
        return nonBlankOrNull(attrs.localeKey) ?: nonBlankOrNull(attrs.name)
    }

    private fun tagsOf(
        relation: GetOnBoardJobsResponse.ManyRelation<GetOnBoardJobsResponse.TagAttributes>?,
    ): List<String> =
        relation?.data.orEmpty().mapNotNull { tag ->
            nonBlankOrNull(tag.attributes?.name) ?: nonBlankOrNull(tag.id)
        }

    private fun nonBlankOrNull(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        const val SOURCE_NAME = "getonboard"
        private const val PROJECTS_HEADING = "About the project"
        private const val LANG_NOT_SPECIFIED = "lang_not_specified"
        private const val CLIENT_MESSAGE = "Get on Board sent an unusable response"
        private val json = Json { ignoreUnknownKeys = true }
    }
}
