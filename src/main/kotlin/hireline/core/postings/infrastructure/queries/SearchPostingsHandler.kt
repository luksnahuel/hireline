package hireline.core.postings.infrastructure.queries

import hireline.core.postings.app.postings.SearchPostings
import hireline.core.postings.app.postings.models.PostingMatchDto
import hireline.core.postings.domain.postings.BlankSearchQuestionError
import hireline.infrastructure.jooq.generated.Tables.POSTINGS
import hireline.infrastructure.jooq.generated.Tables.POSTING_CHUNKS
import hireline.platform.bus.QueryHandler
import hireline.platform.embeddings.Embedding
import hireline.platform.embeddings.Embeddings
import org.jooq.DSLContext
import org.jooq.Table
import org.jooq.impl.DSL.field
import org.jooq.impl.DSL.select
import org.jooq.impl.DSL.value
import org.jooq.impl.SQLDataType

class SearchPostingsHandler(
    private val database: DSLContext,
    private val embeddings: Embeddings,
    private val maxPostings: Int = DEFAULT_MAX_POSTINGS,
    private val maxDistance: Double = DEFAULT_MAX_DISTANCE,
) : QueryHandler<SearchPostings, List<PostingMatchDto>> {
    override fun handle(query: SearchPostings): List<PostingMatchDto> {
        if (query.question.isBlank()) throw BlankSearchQuestionError()
        val result = embeddings.embed(listOf(query.question))
        return closestPostings(result.embeddings.single(), result.model)
    }

    private fun closestPostings(question: Embedding, model: String): List<PostingMatchDto> {
        val closestChunks = closestChunkPerPosting(question, model)
        val postingId = closestChunks.field(POSTING_CHUNKS.POSTING_ID)!!
        val excerpt = closestChunks.field(POSTING_CHUNKS.CONTENT)!!
        val distance = closestChunks.field(DISTANCE, Double::class.java)!!
        return database
            .select(
                POSTINGS.ID,
                POSTINGS.TITLE,
                POSTINGS.COMPANY,
                POSTINGS.PUBLIC_URL,
                POSTINGS.REMOTE,
                POSTINGS.REMOTE_MODALITY,
                POSTINGS.COUNTRIES,
                POSTINGS.SENIORITY,
                POSTINGS.MIN_SALARY,
                POSTINGS.MAX_SALARY,
                excerpt,
                distance,
            )
            .from(closestChunks)
            .join(POSTINGS)
            .on(POSTINGS.ID.eq(postingId))
            .where(distance.le(maxDistance))
            .orderBy(distance.asc(), POSTINGS.ID.asc())
            .limit(maxPostings)
            .fetch { record ->
                PostingMatchDto(
                    postingId = record[POSTINGS.ID].toString(),
                    title = record[POSTINGS.TITLE],
                    company = record[POSTINGS.COMPANY],
                    publicUrl = record[POSTINGS.PUBLIC_URL],
                    remote = record[POSTINGS.REMOTE],
                    remoteModality = record[POSTINGS.REMOTE_MODALITY],
                    countries = record[POSTINGS.COUNTRIES]?.toList().orEmpty(),
                    seniority = record[POSTINGS.SENIORITY],
                    minSalary = record[POSTINGS.MIN_SALARY],
                    maxSalary = record[POSTINGS.MAX_SALARY],
                    excerpt = record[excerpt],
                    distance = record[distance],
                )
            }
    }

    private fun closestChunkPerPosting(question: Embedding, model: String): Table<*> {
        val distance = cosineDistanceTo(question)
        return select(POSTING_CHUNKS.POSTING_ID, POSTING_CHUNKS.CONTENT, distance)
            .distinctOn(POSTING_CHUNKS.POSTING_ID)
            .from(POSTING_CHUNKS)
            .where(POSTING_CHUNKS.EMBEDDING_MODEL.eq(model))
            .orderBy(
                POSTING_CHUNKS.POSTING_ID,
                distance.asc(),
                POSTING_CHUNKS.CHUNK_INDEX.asc(),
            )
            .asTable("closest_chunks")
    }

    private fun cosineDistanceTo(question: Embedding) =
        field(
                "{0} <=> {1}",
                SQLDataType.DOUBLE,
                POSTING_CHUNKS.EMBEDDING,
                value(question, POSTING_CHUNKS.EMBEDDING),
            )
            .`as`(DISTANCE)

    companion object {
        const val DEFAULT_MAX_POSTINGS = 5
        const val DEFAULT_MAX_DISTANCE = 0.6
        private const val DISTANCE = "distance"
    }
}
