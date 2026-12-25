package hireline.core.postings.infrastructure.queries

import hireline.core.postings.app.postings.SearchPostings
import hireline.core.postings.app.postings.models.PostingMatchDto
import hireline.core.postings.domain.postings.EmbeddingVector
import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingId
import hireline.platform.embeddings.Embedding
import hireline.testsupport.core.postings.postings.PostingBuilder
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.core.postings.postings.posting
import hireline.testsupport.platform.embeddings.FakeEmbeddings
import hireline.testsupport.testing.DbTest
import kotlin.math.sqrt
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SearchPostingsHandlerTest : DbTest() {
    @Test
    fun `returns the closest posting first with its details, excerpt and distance`() {
        val farther = scenario.posting {
            title(PostingExamples.TITLE_PLATFORM)
            company(PostingExamples.COMPANY_HORIZON)
            publicUrl(PostingExamples.URL_PLATFORM)
            remote(false)
            remoteModality(null)
            countries(emptyList())
            seniority(null)
            minSalary(null)
            maxSalary(null)
            chunkAt(vector(3f, 4f), PostingExamples.CHUNK_REQUIREMENTS)
        }
        val closer = scenario.posting {
            title(PostingExamples.TITLE_KOTLIN)
            company(PostingExamples.COMPANY_ACME)
            publicUrl(PostingExamples.URL_KOTLIN)
            remote(true)
            remoteModality("fully_remote")
            countries(listOf("AR", "CL"))
            seniority("senior")
            minSalary(5500)
            maxSalary(7500)
            chunkAt(vector(1f), PostingExamples.CHUNK_ABOUT)
        }

        val matches = search()

        assertEquals(
            listOf(
                PostingMatchDto(
                    postingId = closer.id.toString(),
                    title = PostingExamples.TITLE_KOTLIN,
                    company = PostingExamples.COMPANY_ACME,
                    publicUrl = PostingExamples.URL_KOTLIN,
                    remote = true,
                    remoteModality = "fully_remote",
                    countries = listOf("AR", "CL"),
                    seniority = "senior",
                    minSalary = 5500,
                    maxSalary = 7500,
                    excerpt = PostingExamples.CHUNK_ABOUT,
                    distance = 0.0,
                ),
                PostingMatchDto(
                    postingId = farther.id.toString(),
                    title = PostingExamples.TITLE_PLATFORM,
                    company = PostingExamples.COMPANY_HORIZON,
                    publicUrl = PostingExamples.URL_PLATFORM,
                    remote = false,
                    remoteModality = null,
                    countries = emptyList(),
                    seniority = null,
                    minSalary = null,
                    maxSalary = null,
                    excerpt = PostingExamples.CHUNK_REQUIREMENTS,
                    distance = 0.4,
                ),
            ),
            matches,
        )
    }

    @Test
    fun `lists a posting once, with its closest chunk as excerpt`() {
        val saved = scenario.posting {
            chunkAt(vector(3f, 4f), PostingExamples.CHUNK_ABOUT)
            chunkAt(vector(1f), PostingExamples.CHUNK_REQUIREMENTS)
            chunkAt(vector(2f, 4f, 2f, 1f), PostingExamples.CHUNK_BENEFITS)
        }

        val matches = search()

        assertEquals(listOf(saved.id.toString()), matches.map { it.postingId })
        assertEquals(PostingExamples.CHUNK_REQUIREMENTS, matches.single().excerpt)
    }

    @Test
    fun `returns only the five closest postings`() {
        val postings =
            listOf(4, 7, 1, 6, 2, 5, 3).associateWith { rank ->
                scenario.posting { chunkAt(vector(1f, rank * 0.1f)) }
            }

        val matches = search()

        assertEquals(idsOf((1..5).map { postings.getValue(it) }), matches.map { it.postingId })
    }

    @Test
    fun `counts postings rather than chunks towards the limit`() {
        val manyChunks = scenario.posting { repeat(6) { chunkAt(vector(1f)) } }
        val oneChunk = scenario.posting { chunkAt(vector(3f, 4f)) }

        val matches = search()

        assertEquals(idsOf(listOf(manyChunks, oneChunk)), matches.map { it.postingId })
    }

    @Test
    fun `returns an empty list when every posting is beyond the distance limit`() {
        scenario.posting { chunkAt(vector(0f, 1f)) }
        scenario.posting { chunkAt(vector(-1f)) }

        assertEquals(emptyList<PostingMatchDto>(), search())
    }

    @Test
    fun `keeps a posting exactly at the distance limit`() {
        val atLimit = scenario.posting { chunkAt(vector(1f, 1f, 1f, 1f)) }

        val matches = search()

        assertEquals(idsOf(listOf(atLimit)), matches.map { it.postingId })
    }

    @Test
    fun `leaves out a posting just beyond the distance limit`() {
        val related = scenario.posting { chunkAt(vector(1f)) }
        scenario.posting { chunkAt(vectorAtDistance(0.501)) }

        val matches = search()

        assertEquals(idsOf(listOf(related)), matches.map { it.postingId })
    }

    @Test
    fun `orders equally distant postings by posting id`() {
        val second = scenario.posting {
            id(PostingId("00000000-0000-7000-8000-000000000002"))
            chunkAt(vector(1f))
        }
        val first = scenario.posting {
            id(PostingId("00000000-0000-7000-8000-000000000001"))
            chunkAt(vector(1f))
        }

        val matches = search()

        assertEquals(idsOf(listOf(first, second)), matches.map { it.postingId })
    }

    @Test
    fun `ignores chunks embedded by another model`() {
        val comparable = scenario.posting {
            chunkAt(vector(3f, 4f), PostingExamples.CHUNK_ABOUT)
            chunk {
                content(PostingExamples.CHUNK_REQUIREMENTS)
                embedding(vector(1f))
                embeddingModel(OTHER_MODEL)
            }
        }
        scenario.posting {
            chunk {
                embedding(vector(1f))
                embeddingModel(OTHER_MODEL)
            }
        }

        val matches = search()

        assertEquals(idsOf(listOf(comparable)), matches.map { it.postingId })
        assertEquals(PostingExamples.CHUNK_ABOUT, matches.single().excerpt)
    }

    @Test
    fun `returns an empty list when no postings are stored`() {
        assertEquals(emptyList<PostingMatchDto>(), search())
    }

    @Test
    fun `embeds the question exactly as asked`() {
        val question = "  Which remote Kotlin roles are there?\n"

        search(question = question)

        assertEquals(listOf(question), embeddings.lastBatch)
    }

    @Test
    fun `returns only the closest posting when constructed with a limit of one posting`() {
        scenario.posting { chunkAt(vectorAtDistance(0.2)) }
        val closest = scenario.posting { chunkAt(vectorAtDistance(0.1)) }
        scenario.posting { chunkAt(vectorAtDistance(0.3)) }

        val matches = search(maxPostings = 1)

        assertEquals(idsOf(listOf(closest)), matches.map { it.postingId })
    }

    @Test
    fun `applies the distance limit it is constructed with`() {
        val opposite = scenario.posting { chunkAt(vector(-1f)) }
        val closest = scenario.posting { chunkAt(vector(1f)) }
        val unrelated = scenario.posting { chunkAt(vector(0f, 1f)) }

        val matches = search(maxDistance = 2.0)

        assertEquals(
            idsOf(listOf(closest, unrelated, opposite)),
            matches.map { it.postingId },
        )
    }

    private val embeddings = FakeEmbeddings(PostingExamples.EMBEDDING_MODEL)

    private fun search(
        question: String = QUESTION,
        maxPostings: Int = SearchPostingsHandler.DEFAULT_MAX_POSTINGS,
        maxDistance: Double = SearchPostingsHandler.DEFAULT_MAX_DISTANCE,
    ): List<PostingMatchDto> {
        embeddings.willReturn(listOf(Embedding(vector(1f).toFloatArray())))
        return SearchPostingsHandler(dsl, embeddings, maxPostings, maxDistance)
            .handle(SearchPostings(question))
    }

    private fun PostingBuilder.chunkAt(
        embedding: EmbeddingVector,
        content: String = PostingExamples.CHUNK_ABOUT,
    ) = chunk {
        embedding(embedding)
        content(content)
    }

    private fun vector(vararg leading: Float) =
        EmbeddingVector(FloatArray(DIMENSIONS) { index -> leading.getOrElse(index) { 0f } })

    private fun vectorAtDistance(distance: Double): EmbeddingVector {
        val cosine = 1 - distance
        return vector(cosine.toFloat(), sqrt(1 - cosine * cosine).toFloat())
    }

    private fun idsOf(postings: List<Posting>) = postings.map { it.id.toString() }

    companion object {
        private const val DIMENSIONS = 1024
        private const val QUESTION = "Which remote Kotlin roles are there?"
        private const val OTHER_MODEL = "text-embedding-3-small"
    }
}
