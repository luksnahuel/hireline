package hireline.platform.llm.chatcompletions

import hireline.platform.errors.UpstreamError
import java.time.Duration
import org.slf4j.LoggerFactory

internal class RetryPolicy(
    private val waits: List<Duration>,
    private val sleep: (Duration) -> Unit = { wait ->
        val millis = wait.toMillis()
        if (millis > 0) Thread.sleep(millis)
    },
) {
    fun <T> execute(action: () -> T): T {
        for (wait in waits) {
            try {
                return action()
            } catch (e: UpstreamError) {
                if (!e.isRetryable) throw e
                log.warn(
                    "LLM request failed with {}, retrying in {} ms",
                    e.javaClass.simpleName,
                    wait.toMillis(),
                )
                sleep(wait)
            }
        }
        return action()
    }

    private val log = LoggerFactory.getLogger(RetryPolicy::class.java)
}
