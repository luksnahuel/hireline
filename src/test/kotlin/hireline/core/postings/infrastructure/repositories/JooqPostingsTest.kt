package hireline.core.postings.infrastructure.repositories

import hireline.core.postings.domain.postings.EmbeddingVector
import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingChunkId
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.Postings
import hireline.infrastructure.jooq.generated.Tables.POSTINGS
import hireline.infrastructure.jooq.generated.Tables.POSTING_CHUNKS
import hireline.infrastructure.jooq.generated.tables.records.PostingChunksRecord
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.core.postings.postings.posting
import hireline.testsupport.core.postings.postings.postingChunk
import hireline.testsupport.core.postings.postings.postingDetails
import hireline.testsupport.testing.DbTestExtension
import org.jooq.exception.DataAccessException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.RegisterExtension

@Tag("slow")
class JooqPostingsTest : PostingsContractTest() {
    @Test
    fun `rolls back posting update and prior chunk deletion when a replacement chunk fails in Postgres`() {
        val original = posting {
            source(PostingExamples.SOURCE_GETONBOARD)
            externalId(PostingExamples.EXTERNAL_ID_KOTLIN)
            title(PostingExamples.TITLE_KOTLIN)
            contentHash(PostingExamples.HASH_V1)
        }
        val originalChunks =
            listOf(
                postingChunk(original.id) { chunkIndex(0) },
                postingChunk(original.id) { chunkIndex(1) },
                postingChunk(original.id) { chunkIndex(2) },
            )
        postings().saveWithChunks(original, originalChunks)

        val updated =
            Posting.from(
                original
                    .snapshot()
                    .copy(
                        details =
                            postingDetails {
                                title(PostingExamples.TITLE_UPDATED)
                                contentHash(PostingExamples.HASH_V2)
                            },
                    ),
            )
        val validReplacement = postingChunk(original.id) { chunkIndex(0) }
        val wrongDimensionChunk =
            postingChunk(original.id) {
                chunkIndex(1)
                embedding(EmbeddingVector(FloatArray(768) { 0.25f }))
            }

        assertThrows<DataAccessException> {
            postings().saveWithChunks(updated, listOf(validReplacement, wrongDimensionChunk))
        }

        val reloaded =
            requireNotNull(postings().findByExternalId(original.source, original.externalId))
        assertEquals(PostingExamples.TITLE_KOTLIN, reloaded.details.title)
        assertEquals(PostingExamples.HASH_V1, reloaded.details.contentHash)
        assertEquals(originalChunks, chunksOf(original.id))
    }

    @Test
    fun `deleting a posting row with raw SQL cascades to its posting_chunks rows`() {
        val saved =
            db.scenario.posting {
                title(PostingExamples.TITLE_KOTLIN)
                chunk { content(PostingExamples.CHUNK_ABOUT) }
                chunk { content(PostingExamples.CHUNK_REQUIREMENTS) }
            }
        assertEquals(
            2,
            db.dsl.fetchCount(POSTING_CHUNKS, POSTING_CHUNKS.POSTING_ID.eq(saved.id.value)),
        )

        db.dsl.deleteFrom(POSTINGS).where(POSTINGS.ID.eq(saved.id.value)).execute()

        assertEquals(
            0,
            db.dsl.fetchCount(POSTING_CHUNKS, POSTING_CHUNKS.POSTING_ID.eq(saved.id.value)),
        )
    }

    override fun postings(): Postings = db.repositories.postings

    override fun chunksOf(postingId: PostingId): List<PostingChunk> =
        db.dsl
            .selectFrom(POSTING_CHUNKS)
            .where(POSTING_CHUNKS.POSTING_ID.eq(postingId.value))
            .orderBy(POSTING_CHUNKS.CHUNK_INDEX.asc())
            .fetch(::chunkOf)

    private fun chunkOf(record: PostingChunksRecord): PostingChunk =
        PostingChunk.restore(
            id = PostingChunkId(record.id),
            postingId = PostingId(record.postingId),
            chunkIndex = record.chunkIndex,
            content = record.content,
            embeddingModel = record.embeddingModel,
            embedding = EmbeddingVector(record.embedding.toFloatArray()),
            createdAt = record.createdAt.toInstant(),
        )

    @JvmField @RegisterExtension val db = DbTestExtension()
}
