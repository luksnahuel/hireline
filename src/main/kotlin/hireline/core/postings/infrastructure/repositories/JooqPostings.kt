package hireline.core.postings.infrastructure.repositories

import hireline.core.postings.domain.postings.DuplicatePostingError
import hireline.core.postings.domain.postings.EmbeddingVector
import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingChunkId
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.Postings
import hireline.infrastructure.jooq.generated.Tables.POSTINGS
import hireline.infrastructure.jooq.generated.Tables.POSTING_CHUNKS
import hireline.infrastructure.jooq.generated.tables.records.PostingChunksRecord
import hireline.infrastructure.jooq.generated.tables.records.PostingsRecord
import hireline.platform.embeddings.Embedding
import java.time.ZoneOffset
import org.jooq.DSLContext
import org.jooq.exception.DataAccessException
import org.postgresql.util.PSQLException

class JooqPostings(private val database: DSLContext) : Postings {
    override fun findById(id: PostingId): Posting? =
        database.fetchOne(POSTINGS, POSTINGS.ID.eq(id.value))?.let(::postingOf)

    override fun findByExternalId(source: String, externalId: String): Posting? =
        database
            .fetchOne(POSTINGS, POSTINGS.SOURCE.eq(source).and(POSTINGS.EXTERNAL_ID.eq(externalId)))
            ?.let(::postingOf)

    override fun saveWithChunks(posting: Posting, chunks: List<PostingChunk>) {
        posting.validateOwnedChunks(chunks)
        val snapshot = posting.snapshot()
        database.transaction { configuration ->
            val tx = configuration.dsl()
            upsertPosting(tx, snapshot)
            tx.deleteFrom(POSTING_CHUNKS)
                .where(POSTING_CHUNKS.POSTING_ID.eq(snapshot.id.value))
                .execute()
            chunks.forEach { chunk -> insertChunk(tx, chunk) }
        }
    }

    override fun chunksOf(postingId: PostingId): List<PostingChunk> =
        database
            .selectFrom(POSTING_CHUNKS)
            .where(POSTING_CHUNKS.POSTING_ID.eq(postingId.value))
            .orderBy(POSTING_CHUNKS.CHUNK_INDEX.asc())
            .fetch(::chunkOf)

    override fun delete(id: PostingId) {
        database.deleteFrom(POSTINGS).where(POSTINGS.ID.eq(id.value)).execute()
    }

    private fun upsertPosting(dsl: DSLContext, snapshot: Posting.Snapshot) {
        try {
            dsl.insertInto(POSTINGS)
                .set(POSTINGS.ID, snapshot.id.value)
                .set(POSTINGS.SOURCE, snapshot.source)
                .set(POSTINGS.EXTERNAL_ID, snapshot.externalId)
                .set(POSTINGS.TITLE, snapshot.title)
                .set(POSTINGS.COMPANY, snapshot.company)
                .set(POSTINGS.PUBLIC_URL, snapshot.publicUrl)
                .set(POSTINGS.DESCRIPTION, snapshot.description)
                .set(POSTINGS.REMOTE, snapshot.remote)
                .set(POSTINGS.REMOTE_MODALITY, snapshot.remoteModality)
                .set(POSTINGS.COUNTRIES, snapshot.countries.toTypedArray())
                .set(POSTINGS.LANG, snapshot.lang)
                .set(POSTINGS.SENIORITY, snapshot.seniority)
                .set(POSTINGS.MODALITY, snapshot.modality)
                .set(POSTINGS.TAGS, snapshot.tags.toTypedArray())
                .set(POSTINGS.MIN_SALARY, snapshot.minSalary)
                .set(POSTINGS.MAX_SALARY, snapshot.maxSalary)
                .set(POSTINGS.PUBLISHED_AT, snapshot.publishedAt?.atOffset(ZoneOffset.UTC))
                .set(POSTINGS.CONTENT_HASH, snapshot.contentHash)
                .set(POSTINGS.INGESTED_AT, snapshot.ingestedAt.atOffset(ZoneOffset.UTC))
                .set(POSTINGS.UPDATED_AT, snapshot.updatedAt.atOffset(ZoneOffset.UTC))
                .onConflict(POSTINGS.ID)
                .doUpdate()
                .set(POSTINGS.TITLE, snapshot.title)
                .set(POSTINGS.COMPANY, snapshot.company)
                .set(POSTINGS.PUBLIC_URL, snapshot.publicUrl)
                .set(POSTINGS.DESCRIPTION, snapshot.description)
                .set(POSTINGS.REMOTE, snapshot.remote)
                .set(POSTINGS.REMOTE_MODALITY, snapshot.remoteModality)
                .set(POSTINGS.COUNTRIES, snapshot.countries.toTypedArray())
                .set(POSTINGS.LANG, snapshot.lang)
                .set(POSTINGS.SENIORITY, snapshot.seniority)
                .set(POSTINGS.MODALITY, snapshot.modality)
                .set(POSTINGS.TAGS, snapshot.tags.toTypedArray())
                .set(POSTINGS.MIN_SALARY, snapshot.minSalary)
                .set(POSTINGS.MAX_SALARY, snapshot.maxSalary)
                .set(POSTINGS.PUBLISHED_AT, snapshot.publishedAt?.atOffset(ZoneOffset.UTC))
                .set(POSTINGS.CONTENT_HASH, snapshot.contentHash)
                .set(POSTINGS.UPDATED_AT, snapshot.updatedAt.atOffset(ZoneOffset.UTC))
                .execute()
        } catch (e: DataAccessException) {
            if (e.isDuplicateSourceExternalId()) {
                throw DuplicatePostingError(snapshot.source, snapshot.externalId)
            }
            throw e
        }
    }

    private fun insertChunk(dsl: DSLContext, chunk: PostingChunk) {
        dsl.insertInto(POSTING_CHUNKS)
            .set(POSTING_CHUNKS.ID, chunk.id.value)
            .set(POSTING_CHUNKS.POSTING_ID, chunk.postingId.value)
            .set(POSTING_CHUNKS.CHUNK_INDEX, chunk.chunkIndex)
            .set(POSTING_CHUNKS.CONTENT, chunk.content)
            .set(POSTING_CHUNKS.EMBEDDING_MODEL, chunk.embeddingModel)
            .set(POSTING_CHUNKS.EMBEDDING, Embedding(chunk.embedding.toFloatList().toFloatArray()))
            .set(POSTING_CHUNKS.CREATED_AT, chunk.createdAt.atOffset(ZoneOffset.UTC))
            .execute()
    }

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
                ingestedAt = record.ingestedAt.toInstant(),
                updatedAt = record.updatedAt.toInstant(),
            ),
        )

    private fun chunkOf(record: PostingChunksRecord): PostingChunk =
        PostingChunk.restore(
            id = PostingChunkId(record.id),
            postingId = PostingId(record.postingId),
            chunkIndex = record.chunkIndex,
            content = record.content,
            embeddingModel = record.embeddingModel,
            embedding = EmbeddingVector(record.embedding.toFloatList().toFloatArray()),
            createdAt = record.createdAt.toInstant(),
        )

    companion object {
        private const val POSTGRES_UNIQUE_VIOLATION = "23505"
        private const val SOURCE_EXTERNAL_ID_CONSTRAINT = "postings_source_external_id_key"
    }
}
