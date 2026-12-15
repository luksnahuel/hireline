package hireline.testsupport.core.postings.postings

import hireline.core.postings.domain.postings.DuplicatePostingError
import hireline.core.postings.domain.postings.EmbeddingVector
import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.Postings

class MemoryPostings : Postings {
    private val postingsById = LinkedHashMap<PostingId, Posting.Snapshot>()
    private val chunksByPostingId = LinkedHashMap<PostingId, List<PostingChunk>>()

    override fun findById(id: PostingId): Posting? = postingsById[id]?.let(Posting::from)

    override fun findByExternalId(source: String, externalId: String): Posting? =
        postingsById.values
            .firstOrNull { it.source == source && it.externalId == externalId }
            ?.let(Posting::from)

    override fun saveWithChunks(posting: Posting, chunks: List<PostingChunk>) {
        posting.validateOwnedChunks(chunks)
        val snapshot = posting.snapshot()
        val duplicateExists =
            postingsById.values.any { existing ->
                existing.id != snapshot.id &&
                    existing.source == snapshot.source &&
                    existing.externalId == snapshot.externalId
            }
        if (duplicateExists) {
            throw DuplicatePostingError(snapshot.source, snapshot.externalId)
        }
        val orderedCopies = chunks.sortedBy { it.chunkIndex }.map(::copyChunk)
        postingsById[snapshot.id] = snapshot
        chunksByPostingId[snapshot.id] = orderedCopies
    }

    override fun chunksOf(postingId: PostingId): List<PostingChunk> =
        chunksByPostingId[postingId]?.map(::copyChunk).orEmpty()

    override fun delete(id: PostingId) {
        postingsById.remove(id)
        chunksByPostingId.remove(id)
    }

    private fun copyChunk(chunk: PostingChunk): PostingChunk =
        PostingChunk.restore(
            id = chunk.id,
            postingId = chunk.postingId,
            chunkIndex = chunk.chunkIndex,
            content = chunk.content,
            embeddingModel = chunk.embeddingModel,
            embedding = EmbeddingVector(chunk.embedding.toFloatList().toFloatArray()),
            createdAt = chunk.createdAt,
        )
}
