package hireline.core.postings.domain.postings

import hireline.platform.time.Clock
import hireline.testsupport.core.postings.postings.PostingExamples
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

class PostingTest {
    @Test
    fun `creating a posting assigns an id, captures the stopped clock, and keeps all fields`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val details =
            PostingDetails(
                title = PostingExamples.TITLE_KOTLIN,
                company = PostingExamples.COMPANY_ACME,
                publicUrl = PostingExamples.URL_KOTLIN,
                description = PostingExamples.DESCRIPTION_KOTLIN,
                remote = true,
                remoteModality = "fully_remote",
                countries = listOf("AR", "CL", "UY"),
                lang = "en",
                seniority = "senior",
                modality = "full_time",
                tags = listOf("kotlin", "postgresql"),
                minSalary = 5500,
                maxSalary = 7500,
                publishedAt = PostingExamples.PUBLISHED_AT,
                contentHash = PostingExamples.HASH_V1,
            )

        val posting =
            Posting.create(
                source = PostingExamples.SOURCE_GETONBOARD,
                externalId = PostingExamples.EXTERNAL_ID_KOTLIN,
                details = details,
            )

        assertEquals(PostingExamples.SOURCE_GETONBOARD, posting.source)
        assertEquals(PostingExamples.EXTERNAL_ID_KOTLIN, posting.externalId)
        assertEquals(details, posting.details)
        assertEquals(PostingExamples.TITLE_KOTLIN, posting.details.title)
        assertEquals(PostingExamples.COMPANY_ACME, posting.details.company)
        assertEquals(PostingExamples.URL_KOTLIN, posting.details.publicUrl)
        assertEquals(PostingExamples.DESCRIPTION_KOTLIN, posting.details.description)
        assertTrue(posting.details.remote)
        assertEquals("fully_remote", posting.details.remoteModality)
        assertEquals(listOf("AR", "CL", "UY"), posting.details.countries)
        assertEquals("en", posting.details.lang)
        assertEquals("senior", posting.details.seniority)
        assertEquals("full_time", posting.details.modality)
        assertEquals(listOf("kotlin", "postgresql"), posting.details.tags)
        assertEquals(5500, posting.details.minSalary)
        assertEquals(7500, posting.details.maxSalary)
        assertEquals(PostingExamples.PUBLISHED_AT, posting.details.publishedAt)
        assertEquals(PostingExamples.HASH_V1, posting.details.contentHash)
        assertEquals(PostingExamples.INGESTED_AT, posting.ingestedAt)
        assertEquals(PostingExamples.INGESTED_AT, posting.updatedAt)
    }

    @Test
    fun `PostingDetails defensively copies countries and tags, compares by value, and redacts description in toString`() {
        val initialCountries = mutableListOf("AR", "CL")
        val initialTags = mutableListOf("kotlin", "postgresql")
        val details =
            createKotlinDetails(
                countries = initialCountries,
                tags = initialTags,
            )
        val equalCopy =
            createKotlinDetails(
                countries = listOf("AR", "CL"),
                tags = listOf("kotlin", "postgresql"),
            )
        val different = createKotlinDetails(title = PostingExamples.TITLE_UPDATED)
        initialCountries += "BR"
        initialTags += "rust"

        val formatted = details.toString()

        assertEquals(listOf("AR", "CL"), details.countries)
        assertEquals(listOf("kotlin", "postgresql"), details.tags)
        assertEquals(details, equalCopy)
        assertEquals(details.hashCode(), equalCopy.hashCode())
        assertNotEquals(details, different)
        assertTrue(formatted.contains(PostingExamples.TITLE_KOTLIN))
        assertFalse(formatted.contains(PostingExamples.DESCRIPTION_KOTLIN))
    }

    @ParameterizedTest(name = "rejects blank {0}")
    @MethodSource("blankRequiredFields")
    fun `rejects postings with a blank required field naming the field`(
        fieldName: String,
        createWithBlank: () -> Posting,
    ) {
        val error = assertThrows<InvalidPostingError> { createWithBlank() }

        assertTrue(error.message.contains(fieldName), "Expected '$fieldName' in: ${error.message}")
    }

    @Test
    fun `updateFrom with a changed contentHash returns ContentChanged, updates fields and updatedAt, and preserves id and ingestedAt`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val existing = createKotlinPosting()
        val originalId = existing.id
        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        val updatedDetails =
            createKotlinDetails(
                title = PostingExamples.TITLE_UPDATED,
                description = PostingExamples.DESCRIPTION_UPDATED,
                tags = listOf("kotlin", "postgresql", "payments"),
                contentHash = PostingExamples.HASH_V2,
            )

        val change = existing.updateFrom(updatedDetails)

        assertEquals(PostingChanges.ContentChanged, change)
        assertEquals(originalId, existing.id)
        assertEquals(PostingExamples.INGESTED_AT, existing.ingestedAt)
        assertEquals(PostingExamples.UPDATED_AT, existing.updatedAt)
        assertEquals(updatedDetails, existing.details)
        assertEquals(PostingExamples.TITLE_UPDATED, existing.details.title)
        assertEquals(PostingExamples.DESCRIPTION_UPDATED, existing.details.description)
        assertEquals(listOf("kotlin", "postgresql", "payments"), existing.details.tags)
        assertEquals(PostingExamples.HASH_V2, existing.details.contentHash)
    }

    @Test
    fun `updateFrom with the same contentHash and different metadata returns MetadataUpdated while updating metadata and updatedAt`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val existing = createKotlinPosting(tags = listOf("kotlin"))
        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        val updatedDetails =
            createKotlinDetails(
                tags = listOf("kotlin", "postgresql", "fintech"),
                contentHash = PostingExamples.HASH_V1,
            )

        val change = existing.updateFrom(updatedDetails)

        assertEquals(PostingChanges.MetadataUpdated, change)
        assertEquals(listOf("kotlin", "postgresql", "fintech"), existing.details.tags)
        assertEquals(PostingExamples.INGESTED_AT, existing.ingestedAt)
        assertEquals(PostingExamples.UPDATED_AT, existing.updatedAt)
    }

    @Test
    fun `updateFrom with identical details returns Unchanged and preserves state and updatedAt`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val originalDetails = createKotlinDetails()
        val existing =
            Posting.create(
                source = PostingExamples.SOURCE_GETONBOARD,
                externalId = PostingExamples.EXTERNAL_ID_KOTLIN,
                details = originalDetails,
            )
        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        val identicalDetails = createKotlinDetails()

        val change = existing.updateFrom(identicalDetails)

        assertEquals(PostingChanges.Unchanged, change)
        assertEquals(originalDetails, existing.details)
        assertEquals(PostingExamples.INGESTED_AT, existing.ingestedAt)
        assertEquals(PostingExamples.INGESTED_AT, existing.updatedAt)
    }

    @Test
    fun `postings are equal when they share the same id regardless of mutable fields`() {
        val original = createKotlinPosting()
        val sameIdDifferentTitle =
            Posting.from(
                original
                    .snapshot()
                    .copy(details = createKotlinDetails(title = PostingExamples.TITLE_UPDATED)),
            )
        val differentId = createKotlinPosting()

        assertEquals(original, sameIdDifferentTitle)
        assertEquals(original.hashCode(), sameIdDifferentTitle.hashCode())
        assertNotEquals(original, differentId)
    }

    @Test
    fun `reconstituting a posting from a snapshot produces the exact same snapshot`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val original = createKotlinPosting()

        val restored = Posting.from(original.snapshot())

        assertEquals(original.snapshot(), restored.snapshot())
    }

    @Test
    fun `validateOwnedChunks rejects chunks belonging to a different posting`() {
        val posting = createKotlinPosting()
        val foreignChunk =
            PostingChunk.create(
                postingId = PostingId(),
                chunkIndex = 0,
                content = PostingExamples.CHUNK_ABOUT,
                embeddingModel = PostingExamples.EMBEDDING_MODEL,
                embedding = PostingExamples.vector1024(),
            )

        assertThrows<InvalidPostingError> { posting.validateOwnedChunks(listOf(foreignChunk)) }
    }

    @Test
    fun `validateOwnedChunks rejects duplicate chunk indices`() {
        val posting = createKotlinPosting()
        val first =
            PostingChunk.create(
                postingId = posting.id,
                chunkIndex = 0,
                content = PostingExamples.CHUNK_ABOUT,
                embeddingModel = PostingExamples.EMBEDDING_MODEL,
                embedding = PostingExamples.vector1024(1),
            )
        val duplicateIndex =
            PostingChunk.create(
                postingId = posting.id,
                chunkIndex = 0,
                content = PostingExamples.CHUNK_REQUIREMENTS,
                embeddingModel = PostingExamples.EMBEDDING_MODEL,
                embedding = PostingExamples.vector1024(2),
            )

        assertThrows<InvalidPostingError> {
            posting.validateOwnedChunks(listOf(first, duplicateIndex))
        }
    }

    @ParameterizedTest(name = "rejects chunk with {0}")
    @MethodSource("invalidChunkCases")
    fun `PostingChunk rejects negative index, blank content, or blank embeddingModel`(
        createInvalidChunk: () -> PostingChunk,
    ) {
        assertThrows<InvalidPostingError> { createInvalidChunk() }
    }

    @Test
    fun `PostingChunk create captures the stopped clock, compares by value, and redacts content in toString`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val postingId = PostingId()
        val vector = PostingExamples.vector1024(1)
        val chunk =
            PostingChunk.create(
                postingId = postingId,
                chunkIndex = 0,
                content = PostingExamples.CHUNK_ABOUT,
                embeddingModel = PostingExamples.EMBEDDING_MODEL,
                embedding = vector,
            )
        val restoredCopy =
            PostingChunk.restore(
                id = chunk.id,
                postingId = postingId,
                chunkIndex = 0,
                content = PostingExamples.CHUNK_ABOUT,
                embeddingModel = PostingExamples.EMBEDDING_MODEL,
                embedding = vector,
                createdAt = PostingExamples.INGESTED_AT,
            )
        val differentContent =
            PostingChunk.restore(
                id = chunk.id,
                postingId = postingId,
                chunkIndex = 0,
                content = PostingExamples.CHUNK_REQUIREMENTS,
                embeddingModel = PostingExamples.EMBEDDING_MODEL,
                embedding = vector,
                createdAt = PostingExamples.INGESTED_AT,
            )

        val formatted = chunk.toString()

        assertEquals(PostingExamples.INGESTED_AT, chunk.createdAt)
        assertEquals(chunk, restoredCopy)
        assertEquals(chunk.hashCode(), restoredCopy.hashCode())
        assertNotEquals(chunk, differentContent)
        assertTrue(formatted.contains("contentLength=${PostingExamples.CHUNK_ABOUT.length}"))
        assertTrue(formatted.contains(PostingExamples.EMBEDDING_MODEL))
        assertFalse(formatted.contains(PostingExamples.CHUNK_ABOUT))
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    companion object {
        private fun createKotlinDetails(
            title: String = PostingExamples.TITLE_KOTLIN,
            company: String = PostingExamples.COMPANY_ACME,
            publicUrl: String = PostingExamples.URL_KOTLIN,
            description: String = PostingExamples.DESCRIPTION_KOTLIN,
            countries: List<String> = listOf("AR", "CL"),
            tags: List<String> = listOf("kotlin", "postgresql"),
            contentHash: String = PostingExamples.HASH_V1,
        ) =
            PostingDetails(
                title = title,
                company = company,
                publicUrl = publicUrl,
                description = description,
                remote = true,
                remoteModality = "fully_remote",
                countries = countries,
                lang = "en",
                seniority = "senior",
                modality = "full_time",
                tags = tags,
                minSalary = 5500,
                maxSalary = 7500,
                publishedAt = PostingExamples.PUBLISHED_AT,
                contentHash = contentHash,
            )

        private fun createKotlinPosting(
            source: String = PostingExamples.SOURCE_GETONBOARD,
            externalId: String = PostingExamples.EXTERNAL_ID_KOTLIN,
            title: String = PostingExamples.TITLE_KOTLIN,
            company: String = PostingExamples.COMPANY_ACME,
            publicUrl: String = PostingExamples.URL_KOTLIN,
            description: String = PostingExamples.DESCRIPTION_KOTLIN,
            countries: List<String> = listOf("AR", "CL"),
            tags: List<String> = listOf("kotlin", "postgresql"),
            contentHash: String = PostingExamples.HASH_V1,
        ) =
            Posting.create(
                source = source,
                externalId = externalId,
                details =
                    createKotlinDetails(
                        title = title,
                        company = company,
                        publicUrl = publicUrl,
                        description = description,
                        countries = countries,
                        tags = tags,
                        contentHash = contentHash,
                    ),
            )

        @JvmStatic
        fun blankRequiredFields(): List<Arguments> =
            listOf(
                Arguments.of(
                    "source",
                    Named.of("source") { createKotlinPosting(source = "   ") },
                ),
                Arguments.of(
                    "externalId",
                    Named.of("externalId") { createKotlinPosting(externalId = "") },
                ),
                Arguments.of(
                    "title",
                    Named.of("title") { createKotlinPosting(title = "\t\n") },
                ),
                Arguments.of(
                    "company",
                    Named.of("company") { createKotlinPosting(company = " ") },
                ),
                Arguments.of(
                    "publicUrl",
                    Named.of("publicUrl") { createKotlinPosting(publicUrl = "") },
                ),
                Arguments.of(
                    "description",
                    Named.of("description") { createKotlinPosting(description = "  \n ") },
                ),
                Arguments.of(
                    "contentHash",
                    Named.of("contentHash") { createKotlinPosting(contentHash = "") },
                ),
            )

        @JvmStatic
        fun invalidChunkCases(): List<Named<() -> PostingChunk>> {
            val postingId = PostingId()
            val embedding = PostingExamples.vector1024()
            return listOf(
                Named.of("negative chunkIndex") {
                    PostingChunk.create(
                        postingId = postingId,
                        chunkIndex = -1,
                        content = PostingExamples.CHUNK_ABOUT,
                        embeddingModel = PostingExamples.EMBEDDING_MODEL,
                        embedding = embedding,
                    )
                },
                Named.of("blank content") {
                    PostingChunk.create(
                        postingId = postingId,
                        chunkIndex = 0,
                        content = "  \n\t ",
                        embeddingModel = PostingExamples.EMBEDDING_MODEL,
                        embedding = embedding,
                    )
                },
                Named.of("blank embeddingModel") {
                    PostingChunk.create(
                        postingId = postingId,
                        chunkIndex = 0,
                        content = PostingExamples.CHUNK_ABOUT,
                        embeddingModel = "   ",
                        embedding = embedding,
                    )
                },
            )
        }
    }
}
