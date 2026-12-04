package hireline.core.sharedkernel

open class DomainError(override val message: String) : RuntimeException(message)
