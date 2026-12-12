package hireline.core.sharedkernel

import com.github.f4b6a3.uuid.UuidCreator
import com.github.f4b6a3.uuid.exception.InvalidUuidException
import hireline.platform.time.Clock
import java.util.UUID

abstract class Id(val value: UUID) {
    protected constructor() : this(UuidCreator.getTimeOrderedEpoch(Clock.now()))

    protected constructor(raw: String) : this(parseUuid(raw))

    final override fun equals(other: Any?) =
        other is Id && other.javaClass == javaClass && other.value == value

    final override fun hashCode() = value.hashCode()

    final override fun toString() = value.toString()

    companion object {
        private fun parseUuid(raw: String): UUID =
            try {
                UuidCreator.fromString(raw)
            } catch (e: InvalidUuidException) {
                throw InvalidIdError(raw, e)
            }
    }
}
