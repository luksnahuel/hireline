package hireline.core.sharedkernel

class MalformedIdError(raw: String, cause: Throwable) :
    DomainError("'$raw' is not a valid id", cause)
