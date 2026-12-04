package hireline.core.sharedkernel

open class DomainError(override val message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)
