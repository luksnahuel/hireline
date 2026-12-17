package hireline.core.postings.infrastructure.repositories

import hireline.core.postings.domain.postings.DuplicatePostingError
import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingDetails
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.Postings
import hireline.infrastructure.jooq.generated.Tables.POSTINGS
import hireline.infrastructure.jooq.generated.Tables.POSTING_CHUNKS
import hireline.infrastructure.jooq.generated.tables.records.PostingChunksRecord
import hireline.infrastructure.jooq.generated.tables.records.PostingsRecord
import hireline.platform.embeddings.Embedding
import java.time.ZoneOffset
import org.jooq.DSLContext
import org.jooq.TableField
import org.jooq.exception.DataAccessException
import org.postgresql.util.PSQLException

class JooqPostings(private val database: DSLContext) : Postings {
    override fun findByExternalId(source: String, externalId: String): Posting? =
        database
            .fetchOne(POSTINGS, POSTINGS.SOURCE.eq(source).and(POSTINGS.EXTERNAL_ID.eq(externalId)))
            ?.let(::postingOf)

    override fun save(posting: Posting) {
        val snapshot = posting.snapshot()
        database.transaction { configuration -> upsertPosting(configuration.dsl(), snapshot) }
    }

    override fun saveWithChunks(posting: Posting, chunks: List<PostingChunk>) {
        posting.validateOwnedChunks(chunks)
        val snapshot = posting.snapshot()
        database.transaction { configuration ->
            val tx = configuration.dsl()
            upsertPosting(tx, snapshot)
            tx.deleteFrom(POSTING_CHUNKS)
                .where(POSTING_CHUNKS.POSTING_ID.eq(snapshot.id.value))
                .execute()
            if (chunks.isNotEmpty()) {
                tx.batchInsert(chunks.map(::chunkRecordOf)).execute()
            }
        }
    }

    private fun upsertPosting(dsl: DSLContext, snapshot: Posting.Snapshot) {
        val mutableColumns = mutableColumnsOf(snapshot)
        try {
            dsl.insertInto(POSTINGS)
                .set(POSTINGS.ID, snapshot.id.value)
                .set(POSTINGS.SOURCE, snapshot.source)
                .set(POSTINGS.EXTERNAL_ID, snapshot.externalId)
                .set(POSTINGS.INGESTED_AT, snapshot.ingestedAt.atOffset(ZoneOffset.UTC))
                .set(mutableColumns)
                .onConflict(POSTINGS.ID)
                .doUpdate()
                .set(mutableColumns)
                .execute()
        } catch (e: DataAccessException) {
            if (e.isDuplicateSourceExternalId()) {
                throw DuplicatePostingError(snapshot.source, snapshot.externalId)
            }
            throw e
        }
    }

    private fun mutableColumnsOf(
        snapshot: Posting.Snapshot,
    ): Map<TableField<PostingsRecord, *>, Any?> {
        val details = snapshot.details
        return mapOf(
            POSTINGS.TITLE to details.title,
            POSTINGS.COMPANY to details.company,
            POSTINGS.PUBLIC_URL to details.publicUrl,
            POSTINGS.DESCRIPTION to details.description,
            POSTINGS.REMOTE to details.remote,
            POSTINGS.REMOTE_MODALITY to details.remoteModality,
            POSTINGS.COUNTRIES to details.countries.toTypedArray(),
            POSTINGS.LANG to details.lang,
            POSTINGS.SENIORITY to details.seniority,
            POSTINGS.MODALITY to details.modality,
            POSTINGS.TAGS to details.tags.toTypedArray(),
            POSTINGS.MIN_SALARY to details.minSalary,
            POSTINGS.MAX_SALARY to details.maxSalary,
            POSTINGS.PUBLISHED_AT to details.publishedAt?.atOffset(ZoneOffset.UTC),
            POSTINGS.CONTENT_HASH to details.contentHash,
            POSTINGS.UPDATED_AT to snapshot.updatedAt.atOffset(ZoneOffset.UTC),
        )
    }

    private fun chunkRecordOf(chunk: PostingChunk): PostingChunksRecord =
        PostingChunksRecord(
            chunk.id.value,
            chunk.postingId.value,
            chunk.chunkIndex,
            chunk.content,
            chunk.embeddingModel,
            Embedding(chunk.embedding.toFloatArray()),
            chunk.createdAt.atOffset(ZoneOffset.UTC),
        )

    private fun DataAccessException.isDuplicateSourceExternalId(): Boolean {
        if (sqlState() != POSTGRES_UNIQUE_VIOLATION) return false
        val pgError = getCause(PSQLException::class.java) ?: return false
        return pgError.serverErrorMessage?.constraint == SOURCE_EXTERNAL_ID_CONSTRAINT
    }

    private fun postingOf(record: PostingsRecord): Posting =
        Posting.from(
            Posting.Snapshot(
                id = PostingId(record.id),
                source = record.source,
                externalId = record.externalId,
                details =
                    PostingDetails(
                        title = record.title,
                        company = record.company,
                        publicUrl = record.publicUrl,
                        description = record.description,
                        remote = record.remote,
                        remoteModality = record.remoteModality,
                        countries = record.countries?.toList().orEmpty(),
                        lang = record.lang,
                        seniority = record.seniority,
                        modality = record.modality,
                        tags = record.tags?.toList().orEmpty(),
                        minSalary = record.minSalary,
                        maxSalary = record.maxSalary,
                        publishedAt = record.publishedAt?.toInstant(),
                        contentHash = record.contentHash,
                    ),
                ingestedAt = record.ingestedAt.toInstant(),
                updatedAt = record.updatedAt.toInstant(),
            ),
        )

    companion object {
        private const val POSTGRES_UNIQUE_VIOLATION = "23505"
        private const val SOURCE_EXTERNAL_ID_CONSTRAINT = "postings_source_external_id_key"
    }
}
