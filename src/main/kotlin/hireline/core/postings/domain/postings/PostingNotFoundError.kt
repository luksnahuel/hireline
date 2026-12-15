package hireline.core.postings.domain.postings

import hireline.core.sharedkernel.NotFoundError

class PostingNotFoundError(id: PostingId) : NotFoundError("Posting $id does not exist")
