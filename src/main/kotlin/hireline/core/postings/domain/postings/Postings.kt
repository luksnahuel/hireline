package hireline.core.postings.domain.postings

interface Postings {
    fun findByExternalId(source: String, externalId: String): Posting?

    fun save(posting: Posting)

    fun saveWithChunks(posting: Posting, chunks: List<PostingChunk>)
}
