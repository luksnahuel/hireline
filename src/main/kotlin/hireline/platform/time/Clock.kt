package hireline.platform.time

import java.time.Instant
import kotlin.concurrent.Volatile

object Clock {
    @Volatile private var fixed: Instant? = null

    fun now(): Instant = fixed ?: Instant.now()

    fun stoppedAt(instant: Instant) {
        fixed = instant
    }

    fun live() {
        fixed = null
    }
}
