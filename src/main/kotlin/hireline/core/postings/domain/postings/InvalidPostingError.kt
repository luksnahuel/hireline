package hireline.core.postings.domain.postings

import hireline.core.sharedkernel.DomainError

class InvalidPostingError(message: String) : DomainError(message)
