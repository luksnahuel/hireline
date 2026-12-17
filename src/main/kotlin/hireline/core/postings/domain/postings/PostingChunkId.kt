package hireline.core.postings.domain.postings

import hireline.core.sharedkernel.Id
import java.util.UUID

class PostingChunkId : Id {
    constructor() : super()

    constructor(value: UUID) : super(value)
}
