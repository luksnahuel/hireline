package hireline.core.sharedkernel

import com.github.f4b6a3.uuid.UuidCreator
import com.github.f4b6a3.uuid.exception.InvalidUuidException
import java.util.UUID

abstract class Id(val value: UUID) {
    final override fun equals(other: Any?) =
        other is Id && other.javaClass == javaClass && other.value == value

    final override fun hashCode() = value.hashCode()

    final override fun toString() = value.toString()

    abstract class Factory<T : Id>(private val create: (UUID) -> T) {
        fun generate(): T = create(UuidCreator.getTimeOrderedEpoch())

        fun from(raw: String): T =
            try {
                create(UuidCreator.fromString(raw))
            } catch (e: InvalidUuidException) {
                throw MalformedIdError(raw, e)
            }
    }
}
