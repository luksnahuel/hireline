package hireline.core.postings.infrastructure.repositories

import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingId
import hireline.core.postings.domain.postings.Postings
import hireline.testsupport.core.postings.postings.MemoryPostings

class MemoryPostingsTest : PostingsContractTest() {
    override fun postings(): Postings = store

    override fun chunksOf(postingId: PostingId): List<PostingChunk> = store.chunksOf(postingId)

    private val store = MemoryPostings()
}
