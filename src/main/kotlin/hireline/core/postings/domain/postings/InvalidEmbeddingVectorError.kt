package hireline.core.postings.domain.postings

import hireline.core.sharedkernel.DomainError

class InvalidEmbeddingVectorError(message: String) : DomainError(message)
