package hireline.core.postings.domain.postings

import hireline.core.sharedkernel.DomainError

class DuplicatePostingError(source: String, externalId: String) :
    DomainError("Posting '$externalId' from source '$source' already exists")
