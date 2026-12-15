package hireline.core.postings.domain.postings

interface Postings {
    fun findById(id: PostingId): Posting?

    fun get(id: PostingId): Posting = findById(id) ?: throw PostingNotFoundError(id)

    fun findByExternalId(source: String, externalId: String): Posting?

    fun saveWithChunks(posting: Posting, chunks: List<PostingChunk>)

    fun chunksOf(postingId: PostingId): List<PostingChunk>

    fun delete(id: PostingId)
}
