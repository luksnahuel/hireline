package hireline.core.sharedkernel

class InvalidIdError(raw: String, cause: Throwable) : DomainError("'$raw' is not a valid id", cause)
