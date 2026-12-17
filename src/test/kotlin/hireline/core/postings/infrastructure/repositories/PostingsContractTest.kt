package hireline.core.postings.infrastructure.repositories

import hireline.core.postings.domain.postings.DuplicatePostingError
import hireline.core.postings.domain.postings.EmbeddingVector
import hireline.core.postings.domain.postings.InvalidPostingError
import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingChanges
import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.PostingNotFoundError
import hireline.core.postings.domain.postings.Postings
import hireline.platform.time.Clock
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.core.postings.postings.posting
import hireline.testsupport.core.postings.postings.postingChunk
import hireline.testsupport.core.postings.postings.postingDetails
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

abstract class PostingsContractTest {
    @Test
    fun `saves a posting with chunks and returns chunks ordered ascending by chunkIndex`() {
        val posting = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_KOTLIN)
        }
        val chunkZero =
            postingChunk(posting.id) {
                chunkIndex(0)
                content(PostingExamples.CHUNK_ABOUT)
            }
        val chunkOne =
            postingChunk(posting.id) {
                chunkIndex(1)
                content(PostingExamples.CHUNK_REQUIREMENTS)
            }
        val chunkTwo =
            postingChunk(posting.id) {
                chunkIndex(2)
                content(PostingExamples.CHUNK_BENEFITS)
            }

        postings().saveWithChunks(posting, listOf(chunkTwo, chunkZero, chunkOne))

        assertEquals(posting.snapshot(), postings().findById(posting.id)?.snapshot())
        assertEquals(listOf(chunkZero, chunkOne, chunkTwo), postings().chunksOf(posting.id))
    }

    @Test
    fun `round-trips a 1024-dimension embedding float-for-float`() {
        val vector =
            EmbeddingVector(
                FloatArray(1024) { index ->
                    when (index) {
                        0 -> -0.0123f
                        1 -> 1.0e-7f
                        2 -> 0.9999f
                        else -> ((index % 17) - 8) * 0.025f
                    }
                },
            )
        val posting = posting()
        val chunk =
            postingChunk(posting.id) {
                chunkIndex(0)
                embedding(vector)
            }

        postings().saveWithChunks(posting, listOf(chunk))

        val loadedChunk = postings().chunksOf(posting.id).single()
        assertEquals(vector, loadedChunk.embedding)
        assertEquals(vector.toFloatList(), loadedChunk.embedding.toFloatList())
    }

    @Test
    fun `finds a posting by source and externalId and isolates across sources`() {
        val posting = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
        }
        postings().saveWithChunks(posting, emptyList())

        val found =
            postings()
                .findByExternalId(
                    PostingExamples.SOURCE_GETONBOARD,
                    PostingExamples.EXTERNAL_ID_KOTLIN,
                )
        val wrongSource =
            postings()
                .findByExternalId(
                    PostingExamples.SOURCE_LINKEDIN,
                    PostingExamples.EXTERNAL_ID_KOTLIN,
                )

        assertEquals(posting.snapshot(), found?.snapshot())
        assertNull(wrongSource)
    }

    @Test
    fun `unknown posting id returns null from findById, throws PostingNotFoundError from get, and has empty chunks`() {
        val unknownId = PostingId()

        assertNull(postings().findById(unknownId))
        assertThrows<PostingNotFoundError> { postings().get(unknownId) }
        assertEquals(emptyList<PostingChunk>(), postings().chunksOf(unknownId))
    }

    @Test
    fun `saving an existing posting again updates every mutable column and replaces all prior chunks`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val posting = posting {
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
        }
        val initialChunks =
            listOf(
                postingChunk(posting.id) { chunkIndex(0) },
                postingChunk(posting.id) { chunkIndex(1) },
                postingChunk(posting.id) { chunkIndex(2) },
            )
        postings().saveWithChunks(posting, initialChunks)

        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        val updatedDetails = postingDetails {
            title(PostingExamples.TITLE_UPDATED)
            company(PostingExamples.COMPANY_HORIZON)
            publicUrl(PostingExamples.URL_PLATFORM)
            description(PostingExamples.DESCRIPTION_UPDATED)
            remote(false)
            remoteModality("hybrid")
            countries(listOf("MX", "CO"))
            lang("es")
            seniority("staff")
            modality("part_time")
            tags(listOf("kotlin", "kafka", "aws"))
            minSalary(7000)
            maxSalary(9500)
            publishedAt(PostingExamples.UPDATED_AT)
            contentHash(PostingExamples.HASH_V2)
        }
        val change = posting.updateFrom(updatedDetails)
        assertEquals(PostingChanges.ContentChanged, change)
        val replacementChunks =
            listOf(
                postingChunk(posting.id) {
                    chunkIndex(0)
                    content(PostingExamples.CHUNK_ABOUT)
                },
                postingChunk(posting.id) {
                    chunkIndex(1)
                    content(PostingExamples.CHUNK_REQUIREMENTS)
                },
            )

        postings().saveWithChunks(posting, replacementChunks)

        val reloaded = postings().get(posting.id)
        assertEquals(posting.snapshot(), reloaded.snapshot())
        assertEquals(PostingExamples.INGESTED_AT, reloaded.ingestedAt)
        assertEquals(PostingExamples.UPDATED_AT, reloaded.updatedAt)
        assertEquals(replacementChunks, postings().chunksOf(posting.id))
    }

    @Test
    fun `reloaded posting returns Unchanged and preserves updatedAt when applied details match stored state`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val original =
            Posting.create(
                source = PostingExamples.SOURCE_GETONBOARD,
                externalId = PostingExamples.EXTERNAL_ID_KOTLIN,
                details = kotlinDetails(),
            )
        postings().saveWithChunks(original, listOf(postingChunk(original.id) { chunkIndex(0) }))
        val reloaded = postings().get(original.id)
        Clock.stoppedAt(PostingExamples.UPDATED_AT)

        val outcome = reloaded.updateFrom(kotlinDetails())

        assertEquals(PostingChanges.Unchanged, outcome)
        assertEquals(PostingExamples.INGESTED_AT, reloaded.updatedAt)
        assertEquals(original.snapshot(), reloaded.snapshot())
    }

    @Test
    fun `reloaded posting returns MetadataUpdated and persists updated metadata and updatedAt when contentHash is unchanged`() {
        Clock.stoppedAt(PostingExamples.INGESTED_AT)
        val original =
            Posting.create(
                source = PostingExamples.SOURCE_GETONBOARD,
                externalId = PostingExamples.EXTERNAL_ID_KOTLIN,
                details = kotlinDetails(),
            )
        val chunk = postingChunk(original.id) { chunkIndex(0) }
        postings().saveWithChunks(original, listOf(chunk))
        val reloaded = postings().get(original.id)
        Clock.stoppedAt(PostingExamples.UPDATED_AT)
        val metadataUpdatedDetails =
            kotlinDetails(
                tags = listOf("kotlin", "postgresql", "fintech"),
                minSalary = 6000,
                maxSalary = 8000,
            )

        val outcome = reloaded.updateFrom(metadataUpdatedDetails)
        postings().saveWithChunks(reloaded, listOf(chunk))

        val afterUpdate = postings().get(original.id)
        assertEquals(PostingChanges.MetadataUpdated, outcome)
        assertEquals(reloaded.snapshot(), afterUpdate.snapshot())
        assertEquals(PostingExamples.INGESTED_AT, afterUpdate.ingestedAt)
        assertEquals(PostingExamples.UPDATED_AT, afterUpdate.updatedAt)
        assertEquals(listOf("kotlin", "postgresql", "fintech"), afterUpdate.tags)
        assertEquals(6000, afterUpdate.minSalary)
        assertEquals(8000, afterUpdate.maxSalary)
        assertEquals(listOf(chunk), postings().chunksOf(original.id))
    }

    @Test
    fun `round-trips a posting with null optional fields and empty countries and tags`() {
        val minimal = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_PLATFORM)
            remote(false)
            remoteModality(null)
            countries(emptyList())
            lang(null)
            seniority(null)
            modality(null)
            tags(emptyList())
            minSalary(null)
            maxSalary(null)
            publishedAt(null)
        }

        postings().saveWithChunks(minimal, emptyList())

        val reloaded = postings().get(minimal.id)
        assertEquals(minimal.snapshot(), reloaded.snapshot())
        assertNull(reloaded.remoteModality)
        assertEquals(emptyList<String>(), reloaded.countries)
        assertNull(reloaded.lang)
        assertNull(reloaded.seniority)
        assertNull(reloaded.modality)
        assertEquals(emptyList<String>(), reloaded.tags)
        assertNull(reloaded.minSalary)
        assertNull(reloaded.maxSalary)
        assertNull(reloaded.publishedAt)
    }

    @Test
    fun `saving an existing posting with an empty chunk list keeps the posting and removes its chunks`() {
        val posting = posting()
        postings()
            .saveWithChunks(
                posting,
                listOf(postingChunk(posting.id) { chunkIndex(0) }),
            )

        postings().saveWithChunks(posting, emptyList())

        assertEquals(posting.snapshot(), postings().findById(posting.id)?.snapshot())
        assertEquals(emptyList<PostingChunk>(), postings().chunksOf(posting.id))
    }

    @Test
    fun `saving a different posting with a duplicate source and externalId throws DuplicatePostingError leaving original intact`() {
        val original = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_KOTLIN)
        }
        val originalChunk = postingChunk(original.id) { chunkIndex(0) }
        postings().saveWithChunks(original, listOf(originalChunk))

        val duplicate = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_UPDATED)
        }

        assertThrows<DuplicatePostingError> {
            postings()
                .saveWithChunks(duplicate, listOf(postingChunk(duplicate.id) { chunkIndex(0) }))
        }

        assertEquals(original.snapshot(), postings().findById(original.id)?.snapshot())
        assertEquals(listOf(originalChunk), postings().chunksOf(original.id))
        assertNull(postings().findById(duplicate.id))
    }

    @Test
    fun `stores two postings that share the same externalId under different sources`() {
        val getOnBoard = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
        }
        val linkedIn = posting {
            source(PostingExamples.SOURCE_LINKEDIN)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
        }

        postings().saveWithChunks(getOnBoard, emptyList())
        postings().saveWithChunks(linkedIn, emptyList())

        assertEquals(
            getOnBoard.snapshot(),
            postings()
                .findByExternalId(
                    PostingExamples.SOURCE_GETONBOARD,
                    PostingExamples.EXTERNAL_ID_KOTLIN,
                )
                ?.snapshot(),
        )
        assertEquals(
            linkedIn.snapshot(),
            postings()
                .findByExternalId(
                    PostingExamples.SOURCE_LINKEDIN,
                    PostingExamples.EXTERNAL_ID_KOTLIN,
                )
                ?.snapshot(),
        )
    }

    @Test
    fun `rejecting foreign or duplicate-index chunks leaves an existing posting and its prior chunks untouched`() {
        val existing = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_KOTLIN)
        }
        val originalChunk = postingChunk(existing.id) { chunkIndex(0) }
        postings().saveWithChunks(existing, listOf(originalChunk))

        val updated =
            Posting.from(
                existing
                    .snapshot()
                    .copy(details = postingDetails { title(PostingExamples.TITLE_UPDATED) }),
            )
        val foreignChunk = postingChunk(PostingId()) { chunkIndex(0) }
        val duplicateIndexChunks =
            listOf(
                postingChunk(existing.id) { chunkIndex(0) },
                postingChunk(existing.id) { chunkIndex(0) },
            )

        assertThrows<InvalidPostingError> {
            postings().saveWithChunks(updated, listOf(foreignChunk))
        }
        assertThrows<InvalidPostingError> {
            postings().saveWithChunks(updated, duplicateIndexChunks)
        }

        assertEquals(PostingExamples.TITLE_KOTLIN, postings().get(existing.id).title)
        assertEquals(listOf(originalChunk), postings().chunksOf(existing.id))
    }

    @Test
    fun `deleting a posting removes it and its chunks without affecting other postings, and deleting an unknown id is a no-op`() {
        val target = posting()
        val targetChunk = postingChunk(target.id) { chunkIndex(0) }
        val survivor = posting()
        val survivorChunk = postingChunk(survivor.id) { chunkIndex(0) }
        postings().saveWithChunks(target, listOf(targetChunk))
        postings().saveWithChunks(survivor, listOf(survivorChunk))

        postings().delete(target.id)
        postings().delete(PostingId())

        assertNull(postings().findById(target.id))
        assertEquals(emptyList<PostingChunk>(), postings().chunksOf(target.id))
        assertEquals(survivor.snapshot(), postings().findById(survivor.id)?.snapshot())
        assertEquals(listOf(survivorChunk), postings().chunksOf(survivor.id))
    }

    @Test
    fun `chunksOf returns only chunks belonging to the requested posting`() {
        val first = posting()
        val firstChunk =
            postingChunk(first.id) {
                chunkIndex(0)
                content(PostingExamples.CHUNK_ABOUT)
            }
        val second = posting()
        val secondChunk =
            postingChunk(second.id) {
                chunkIndex(0)
                content(PostingExamples.CHUNK_BENEFITS)
            }
        postings().saveWithChunks(first, listOf(firstChunk))
        postings().saveWithChunks(second, listOf(secondChunk))

        assertEquals(listOf(firstChunk), postings().chunksOf(first.id))
        assertEquals(listOf(secondChunk), postings().chunksOf(second.id))
    }

    @Test
    fun `reading a posting twice reconstructs fresh isolated instances each time`() {
        val posting = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_KOTLIN)
        }
        val chunk = postingChunk(posting.id) { chunkIndex(0) }
        postings().saveWithChunks(posting, listOf(chunk))

        val firstRead = postings().get(posting.id)
        val secondRead = postings().get(posting.id)

        firstRead.updateFrom(postingDetails { title(PostingExamples.TITLE_UPDATED) })

        assertNotSame(posting, firstRead)
        assertNotSame(firstRead, secondRead)
        assertEquals(PostingExamples.TITLE_KOTLIN, postings().get(posting.id).title)
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    protected abstract fun postings(): Postings

    private fun kotlinDetails(
        tags: List<String> = listOf("kotlin", "postgresql"),
        minSalary: Int? = 5500,
        maxSalary: Int? = 7500,
    ) = postingDetails {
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
        tags(tags)
        minSalary(minSalary)
        maxSalary(maxSalary)
        publishedAt(PostingExamples.PUBLISHED_AT)
        contentHash(PostingExamples.HASH_V1)
    }
}
