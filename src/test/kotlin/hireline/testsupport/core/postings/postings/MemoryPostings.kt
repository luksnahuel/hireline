package hireline.testsupport.core.postings.postings

import hireline.core.postings.domain.postings.DuplicatePostingError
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
        postingsById[snapshot.id] = snapshot
        chunksByPostingId[snapshot.id] = chunks.sortedBy { it.chunkIndex }
    }

    override fun chunksOf(postingId: PostingId): List<PostingChunk> =
        chunksByPostingId[postingId].orEmpty()

    override fun delete(id: PostingId) {
        postingsById.remove(id)
        chunksByPostingId.remove(id)
    }
}
