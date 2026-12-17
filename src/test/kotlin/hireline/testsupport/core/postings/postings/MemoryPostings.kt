package hireline.testsupport.core.postings.postings

import hireline.core.postings.domain.postings.DuplicatePostingError
import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.Postings

class MemoryPostings : Postings {
    private val postingsById = LinkedHashMap<PostingId, Posting.Snapshot>()
    private val chunksByPostingId = LinkedHashMap<PostingId, List<PostingChunk>>()

    override fun findByExternalId(source: String, externalId: String): Posting? =
        postingsById.values
            .firstOrNull { it.source == source && it.externalId == externalId }
            ?.let(Posting::from)

    override fun save(posting: Posting) {
        val snapshot = posting.snapshot()
        ensureUniqueExternalId(snapshot)
        postingsById[snapshot.id] = snapshot
    }

    override fun saveWithChunks(posting: Posting, chunks: List<PostingChunk>) {
        posting.validateOwnedChunks(chunks)
        val snapshot = posting.snapshot()
        ensureUniqueExternalId(snapshot)
        postingsById[snapshot.id] = snapshot
        chunksByPostingId[snapshot.id] = chunks.sortedBy { it.chunkIndex }
    }

    fun all(): List<Posting> = postingsById.values.map(Posting::from)

    fun chunksOf(postingId: PostingId): List<PostingChunk> = chunksByPostingId[postingId].orEmpty()

    private fun ensureUniqueExternalId(snapshot: Posting.Snapshot) {
        val duplicateExists =
            postingsById.values.any { existing ->
                existing.id != snapshot.id &&
                    existing.source == snapshot.source &&
                    existing.externalId == snapshot.externalId
            }
        if (duplicateExists) {
            throw DuplicatePostingError(snapshot.source, snapshot.externalId)
        }
    }
}
