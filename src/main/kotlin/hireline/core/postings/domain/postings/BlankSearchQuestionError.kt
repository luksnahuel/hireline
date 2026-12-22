package hireline.core.postings.domain.postings

import hireline.core.sharedkernel.DomainError

class BlankSearchQuestionError : DomainError("A search question can't be blank")
