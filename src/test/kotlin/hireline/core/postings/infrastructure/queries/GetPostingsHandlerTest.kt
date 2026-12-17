package hireline.core.postings.infrastructure.queries

import hireline.core.postings.app.postings.GetPostings
import hireline.core.postings.app.postings.models.PostingSummaryDto
import hireline.platform.time.Clock
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.core.postings.postings.posting
import hireline.testsupport.testing.DbTest
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GetPostingsHandlerTest : DbTest() {
    @Test
    fun `returns an empty list when no postings exist`() {
        assertEquals(emptyList<PostingSummaryDto>(), handler().handle(GetPostings))
    }

    @Test
    fun `returns posting summaries ordered by publishedAt desc nulls last then ingestedAt desc with exact fields and chunk counts`() {
        val olderPublished = Instant.parse("2026-12-10T10:00:00Z")
        val newerPublished = Instant.parse("2026-12-14T18:30:00Z")
        val earlierIngested = Instant.parse("2026-12-15T12:00:00Z")
        val laterIngested = Instant.parse("2026-12-15T13:00:00Z")

        val oldest = scenario.posting {
            externalId("older-1")
            title(PostingExamples.TITLE_PLATFORM)
            company(PostingExamples.COMPANY_HORIZON)
            publicUrl(PostingExamples.URL_PLATFORM)
            remote(false)
            remoteModality(null)
            countries(emptyList())
            lang(null)
            seniority(null)
            modality(null)
            tags(emptyList())
            minSalary(null)
            maxSalary(null)
            publishedAt(olderPublished)
            ingestedAt(laterIngested)
            updatedAt(laterIngested)
        }
        Clock.stoppedAt(earlierIngested)
        val newestLaterIngested = scenario.posting {
            externalId("newest-later-2")
            title(PostingExamples.TITLE_KOTLIN)
            company(PostingExamples.COMPANY_ACME)
            publicUrl(PostingExamples.URL_KOTLIN)
            remote(true)
            remoteModality("fully_remote")
            countries(listOf("AR", "CL"))
            lang("en")
            seniority("senior")
            modality("full_time")
            tags(listOf("kotlin", "postgresql"))
            minSalary(5500)
            maxSalary(7500)
            publishedAt(newerPublished)
            ingestedAt(laterIngested)
            updatedAt(laterIngested)
            chunk { content(PostingExamples.CHUNK_ABOUT) }
            chunk { content(PostingExamples.CHUNK_REQUIREMENTS) }
        }
        Clock.stoppedAt(laterIngested)
        val newestEarlierIngested = scenario.posting {
            externalId("newest-earlier-3")
            title(PostingExamples.TITLE_UPDATED)
            company(PostingExamples.COMPANY_ACME)
            publicUrl(PostingExamples.URL_KOTLIN)
            publishedAt(newerPublished)
            ingestedAt(earlierIngested)
            updatedAt(earlierIngested)
            chunk { content(PostingExamples.CHUNK_ABOUT) }
        }
        val unpublished = scenario.posting {
            externalId("unpublished-4")
            title("Senior Data Engineer")
            company("Andes Fintech")
            publishedAt(null)
            ingestedAt(laterIngested)
            updatedAt(laterIngested)
            chunk { content(PostingExamples.CHUNK_BENEFITS) }
        }

        val summaries = handler().handle(GetPostings)

        assertEquals(
            listOf(
                PostingSummaryDto(
                    id = newestLaterIngested.id.toString(),
                    source = newestLaterIngested.source,
                    externalId = "newest-later-2",
                    title = PostingExamples.TITLE_KOTLIN,
                    company = PostingExamples.COMPANY_ACME,
                    publicUrl = PostingExamples.URL_KOTLIN,
                    remote = true,
                    remoteModality = "fully_remote",
                    countries = listOf("AR", "CL"),
                    lang = "en",
                    seniority = "senior",
                    modality = "full_time",
                    tags = listOf("kotlin", "postgresql"),
                    minSalary = 5500,
                    maxSalary = 7500,
                    publishedAt = newerPublished.toString(),
                    ingestedAt = laterIngested.toString(),
                    updatedAt = laterIngested.toString(),
                    chunkCount = 2,
                ),
                PostingSummaryDto(
                    id = newestEarlierIngested.id.toString(),
                    source = newestEarlierIngested.source,
                    externalId = "newest-earlier-3",
                    title = PostingExamples.TITLE_UPDATED,
                    company = PostingExamples.COMPANY_ACME,
                    publicUrl = PostingExamples.URL_KOTLIN,
                    remote = newestEarlierIngested.details.remote,
                    remoteModality = newestEarlierIngested.details.remoteModality,
                    countries = newestEarlierIngested.details.countries,
                    lang = newestEarlierIngested.details.lang,
                    seniority = newestEarlierIngested.details.seniority,
                    modality = newestEarlierIngested.details.modality,
                    tags = newestEarlierIngested.details.tags,
                    minSalary = newestEarlierIngested.details.minSalary,
                    maxSalary = newestEarlierIngested.details.maxSalary,
                    publishedAt = newerPublished.toString(),
                    ingestedAt = earlierIngested.toString(),
                    updatedAt = earlierIngested.toString(),
                    chunkCount = 1,
                ),
                PostingSummaryDto(
                    id = oldest.id.toString(),
                    source = oldest.source,
                    externalId = "older-1",
                    title = PostingExamples.TITLE_PLATFORM,
                    company = PostingExamples.COMPANY_HORIZON,
                    publicUrl = PostingExamples.URL_PLATFORM,
                    remote = false,
                    remoteModality = null,
                    countries = emptyList(),
                    lang = null,
                    seniority = null,
                    modality = null,
                    tags = emptyList(),
                    minSalary = null,
                    maxSalary = null,
                    publishedAt = olderPublished.toString(),
                    ingestedAt = laterIngested.toString(),
                    updatedAt = laterIngested.toString(),
                    chunkCount = 0,
                ),
                PostingSummaryDto(
                    id = unpublished.id.toString(),
                    source = unpublished.source,
                    externalId = "unpublished-4",
                    title = "Senior Data Engineer",
                    company = "Andes Fintech",
                    publicUrl = unpublished.details.publicUrl,
                    remote = unpublished.details.remote,
                    remoteModality = unpublished.details.remoteModality,
                    countries = unpublished.details.countries,
                    lang = unpublished.details.lang,
                    seniority = unpublished.details.seniority,
                    modality = unpublished.details.modality,
                    tags = unpublished.details.tags,
                    minSalary = unpublished.details.minSalary,
                    maxSalary = unpublished.details.maxSalary,
                    publishedAt = null,
                    ingestedAt = laterIngested.toString(),
                    updatedAt = laterIngested.toString(),
                    chunkCount = 1,
                ),
            ),
            summaries,
        )
    }

    private fun handler() = GetPostingsHandler(dsl)
}
