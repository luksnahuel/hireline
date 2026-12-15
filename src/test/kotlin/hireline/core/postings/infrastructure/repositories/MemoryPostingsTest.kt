package hireline.core.postings.infrastructure.repositories

import hireline.core.postings.domain.postings.Postings
import hireline.testsupport.core.postings.postings.MemoryPostings

class MemoryPostingsTest : PostingsContractTest() {
    override fun postings(): Postings = store

    private val store = MemoryPostings()
}
