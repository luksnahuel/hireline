package hireline.core.postings.infrastructure.queries

import hireline.core.postings.app.postings.GetPostings
import hireline.core.postings.app.postings.models.PostingSummaryDto
import hireline.infrastructure.jooq.generated.Tables.POSTINGS
import hireline.infrastructure.jooq.generated.Tables.POSTING_CHUNKS
import hireline.platform.bus.QueryHandler
import org.jooq.DSLContext
import org.jooq.impl.DSL.count

class GetPostingsHandler(private val database: DSLContext) :
    QueryHandler<GetPostings, List<PostingSummaryDto>> {
    override fun handle(query: GetPostings): List<PostingSummaryDto> {
        val chunkCount = count(POSTING_CHUNKS.ID).`as`("chunk_count")
        return database
            .select(
                POSTINGS.ID,
                POSTINGS.SOURCE,
                POSTINGS.EXTERNAL_ID,
                POSTINGS.TITLE,
                POSTINGS.COMPANY,
                POSTINGS.PUBLIC_URL,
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
                POSTINGS.INGESTED_AT,
                POSTINGS.UPDATED_AT,
                chunkCount,
            )
            .from(POSTINGS)
            .leftJoin(POSTING_CHUNKS)
            .on(POSTING_CHUNKS.POSTING_ID.eq(POSTINGS.ID))
            .groupBy(POSTINGS.ID)
            .orderBy(
                POSTINGS.PUBLISHED_AT.desc().nullsLast(),
                POSTINGS.INGESTED_AT.desc(),
                POSTINGS.ID.desc(),
            )
            .fetch { record ->
                PostingSummaryDto(
                    id = record[POSTINGS.ID].toString(),
                    source = record[POSTINGS.SOURCE],
                    externalId = record[POSTINGS.EXTERNAL_ID],
                    title = record[POSTINGS.TITLE],
                    company = record[POSTINGS.COMPANY],
                    publicUrl = record[POSTINGS.PUBLIC_URL],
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
                    ingestedAt = record[POSTINGS.INGESTED_AT].toInstant().toString(),
                    updatedAt = record[POSTINGS.UPDATED_AT].toInstant().toString(),
                    chunkCount = record[chunkCount],
                )
            }
    }
}
