package hireline.core.postings.infrastructure.queries

import hireline.core.postings.app.postings.GetPosting
import hireline.core.postings.app.postings.models.PostingChunkDto
import hireline.core.postings.app.postings.models.PostingDetailDto
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.PostingNotFoundError
import hireline.infrastructure.jooq.generated.Tables.POSTINGS
import hireline.infrastructure.jooq.generated.Tables.POSTING_CHUNKS
import hireline.platform.bus.QueryHandler
import java.util.UUID
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL.multiset
import org.jooq.impl.DSL.select

class GetPostingHandler(private val database: DSLContext) :
    QueryHandler<GetPosting, PostingDetailDto> {
    override fun handle(query: GetPosting): PostingDetailDto {
        val id = PostingId(query.postingId)
        val chunks = chunksOf(POSTINGS.ID)
        return database
            .select(
                POSTINGS.ID,
                POSTINGS.SOURCE,
                POSTINGS.EXTERNAL_ID,
                POSTINGS.TITLE,
                POSTINGS.COMPANY,
                POSTINGS.PUBLIC_URL,
                POSTINGS.DESCRIPTION,
                POSTINGS.REMOTE,
                POSTINGS.REMOTE_MODALITY,
                POSTINGS.COUNTRIES,
                POSTINGS.LANG,
                POSTINGS.SENIORITY,
                POSTINGS.MODALITY,
                POSTINGS.TAGS,
                POSTINGS.MIN_SALARY,
                POSTINGS.MAX_SALARY,
                POSTINGS.PUBLISHED_AT,
                POSTINGS.CONTENT_HASH,
                POSTINGS.INGESTED_AT,
                POSTINGS.UPDATED_AT,
                chunks,
            )
            .from(POSTINGS)
            .where(POSTINGS.ID.eq(id.value))
            .fetchOne { record ->
                PostingDetailDto(
                    id = record[POSTINGS.ID].toString(),
                    source = record[POSTINGS.SOURCE],
                    externalId = record[POSTINGS.EXTERNAL_ID],
                    title = record[POSTINGS.TITLE],
                    company = record[POSTINGS.COMPANY],
                    publicUrl = record[POSTINGS.PUBLIC_URL],
                    description = record[POSTINGS.DESCRIPTION],
                    remote = record[POSTINGS.REMOTE],
                    remoteModality = record[POSTINGS.REMOTE_MODALITY],
                    countries = record[POSTINGS.COUNTRIES]?.toList().orEmpty(),
                    lang = record[POSTINGS.LANG],
                    seniority = record[POSTINGS.SENIORITY],
                    modality = record[POSTINGS.MODALITY],
                    tags = record[POSTINGS.TAGS]?.toList().orEmpty(),
                    minSalary = record[POSTINGS.MIN_SALARY],
                    maxSalary = record[POSTINGS.MAX_SALARY],
                    publishedAt = record[POSTINGS.PUBLISHED_AT]?.toInstant()?.toString(),
                    contentHash = record[POSTINGS.CONTENT_HASH],
                    ingestedAt = record[POSTINGS.INGESTED_AT].toInstant().toString(),
                    updatedAt = record[POSTINGS.UPDATED_AT].toInstant().toString(),
                    chunks = record[chunks],
                )
            } ?: throw PostingNotFoundError(id)
    }

    private fun chunksOf(postingId: Field<UUID>): Field<List<PostingChunkDto>> =
        multiset(
                select(
                        POSTING_CHUNKS.ID,
                        POSTING_CHUNKS.CHUNK_INDEX,
                        POSTING_CHUNKS.CONTENT,
                        POSTING_CHUNKS.EMBEDDING_MODEL,
                        POSTING_CHUNKS.CREATED_AT,
                    )
                    .from(POSTING_CHUNKS)
                    .where(POSTING_CHUNKS.POSTING_ID.eq(postingId))
                    .orderBy(POSTING_CHUNKS.CHUNK_INDEX.asc()),
            )
            .convertFrom { records ->
                records.map { (id, chunkIndex, content, embeddingModel, createdAt) ->
                    PostingChunkDto(
                        id = id.toString(),
                        chunkIndex = chunkIndex,
                        content = content,
                        embeddingModel = embeddingModel,
                        createdAt = createdAt.toInstant().toString(),
                    )
                }
            }
}
