package hireline.platform

import java.sql.SQLException
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.TimeSource
import org.slf4j.LoggerFactory

fun retryDatabaseConnection(
    delay: Duration = 1.seconds,
    timeout: Duration = 60.seconds,
    action: () -> Unit,
) {
    val started = TimeSource.Monotonic.markNow()
    var attempts = 0
    while (true) {
        attempts++
        try {
            action()
            return
        } catch (e: SQLException) {
            handleFailure(e, attempts, started.elapsedNow(), timeout, delay)
        }
    }
}

private fun handleFailure(
    error: SQLException,
    attempts: Int,
    elapsed: Duration,
    timeout: Duration,
    delay: Duration,
) {
    if (error.sqlState != POSTGRES_UNABLE_TO_CONNECT) {
        log.error("not retrying: SQLState {}", error.sqlState)
        throw error
    }
    if (elapsed >= timeout) {
        log.error(
            "gave up after {} attempts in {} s, last SQLState {}",
            attempts,
            formatSeconds(elapsed),
            error.sqlState,
        )
        throw error
    }
    log.warn("attempt {} failed (SQLState {}), retrying in {}", attempts, error.sqlState, delay)
    Thread.sleep(delay.inWholeMilliseconds)
}

private fun formatSeconds(duration: Duration): String =
    "%.1f".format(Locale.ROOT, duration.toDouble(DurationUnit.SECONDS))

private const val POSTGRES_UNABLE_TO_CONNECT = "08001"
private val log = LoggerFactory.getLogger("hireline.platform.Retry")
