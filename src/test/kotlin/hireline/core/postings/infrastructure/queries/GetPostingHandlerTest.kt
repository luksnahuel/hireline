package hireline.core.postings.infrastructure.queries

import hireline.core.postings.app.postings.GetPosting
import hireline.core.postings.app.postings.models.PostingChunkDto
import hireline.core.postings.app.postings.models.PostingDetailDto
import hireline.core.postings.domain.postings.PostingChunkId
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.PostingNotFoundError
import hireline.core.sharedkernel.InvalidIdError
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.core.postings.postings.posting
import hireline.testsupport.testing.DbTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class GetPostingHandlerTest : DbTest() {
    @Test
    fun `returns full posting details with chunks ordered ascending by chunkIndex`() {
        val firstChunkId = PostingChunkId()
        val secondChunkId = PostingChunkId()
        val saved = scenario.posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_KOTLIN)
            company(PostingExamples.COMPANY_ACME)
            publicUrl(PostingExamples.URL_KOTLIN)
            description(PostingExamples.DESCRIPTION_KOTLIN)
            remote(true)
            remoteModality("fully_remote")
            countries(listOf("AR", "CL"))
            lang("en")
            seniority("senior")
            modality("full_time")
            tags(listOf("kotlin", "postgresql"))
            minSalary(5500)
            maxSalary(7500)
            publishedAt(PostingExamples.PUBLISHED_AT)
            contentHash(PostingExamples.HASH_V1)
            ingestedAt(PostingExamples.INGESTED_AT)
            updatedAt(PostingExamples.UPDATED_AT)
            chunk {
                id(secondChunkId)
                chunkIndex(1)
                content(PostingExamples.CHUNK_REQUIREMENTS)
                embeddingModel(PostingExamples.EMBEDDING_MODEL)
                createdAt(PostingExamples.UPDATED_AT)
            }
            chunk {
                id(firstChunkId)
                chunkIndex(0)
                content(PostingExamples.CHUNK_ABOUT)
                embeddingModel(PostingExamples.EMBEDDING_MODEL)
                createdAt(PostingExamples.INGESTED_AT)
            }
        }

        val detail = handler().handle(GetPosting(saved.id.toString()))

        assertEquals(
            PostingDetailDto(
                id = saved.id.toString(),
                source = PostingExamples.SOURCE_GETONBOARD,
                externalId = PostingExamples.EXTERNAL_ID_KOTLIN,
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                publicUrl = PostingExamples.URL_KOTLIN,
                description = PostingExamples.DESCRIPTION_KOTLIN,
                remote = true,
                remoteModality = "fully_remote",
                countries = listOf("AR", "CL"),
                lang = "en",
                seniority = "senior",
                modality = "full_time",
                tags = listOf("kotlin", "postgresql"),
                minSalary = 5500,
                maxSalary = 7500,
                publishedAt = PostingExamples.PUBLISHED_AT.toString(),
                contentHash = PostingExamples.HASH_V1,
                ingestedAt = PostingExamples.INGESTED_AT.toString(),
                updatedAt = PostingExamples.UPDATED_AT.toString(),
                chunks =
                    listOf(
                        PostingChunkDto(
                            id = firstChunkId.toString(),
                            chunkIndex = 0,
                            content = PostingExamples.CHUNK_ABOUT,
                            embeddingModel = PostingExamples.EMBEDDING_MODEL,
                            createdAt = PostingExamples.INGESTED_AT.toString(),
                        ),
                        PostingChunkDto(
                            id = secondChunkId.toString(),
                            chunkIndex = 1,
                            content = PostingExamples.CHUNK_REQUIREMENTS,
                            embeddingModel = PostingExamples.EMBEDDING_MODEL,
                            createdAt = PostingExamples.UPDATED_AT.toString(),
                        ),
                    ),
            ),
            detail,
        )
    }

    @Test
    fun `returns a posting with an empty chunk list when it has no chunks`() {
        val saved = scenario.posting { publishedAt(null) }

        val detail = handler().handle(GetPosting(saved.id.toString()))

        assertEquals(saved.id.toString(), detail.id)
        assertEquals(emptyList<PostingChunkDto>(), detail.chunks)
    }

    @Test
    fun `throws PostingNotFoundError when the posting does not exist`() {
        val missingId = PostingId()

        assertThrows<PostingNotFoundError> { handler().handle(GetPosting(missingId.toString())) }
    }

    @Test
    fun `throws InvalidIdError when the posting id is malformed`() {
        assertThrows<InvalidIdError> { handler().handle(GetPosting("not-a-uuid")) }
    }

    private fun handler() = GetPostingHandler(dsl)
}
