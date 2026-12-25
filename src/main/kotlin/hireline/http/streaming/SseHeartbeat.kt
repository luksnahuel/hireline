package hireline.http.streaming

import io.javalin.http.sse.SseClient
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SseHeartbeat(private val interval: Duration) {
    init {
        require(interval > Duration.ZERO) { "interval must be positive: $interval" }
    }

    fun beatWhile(client: SseClient, work: () -> Unit) {
        val finished = CountDownLatch(1)
        val beating = Thread.startVirtualThread { beatUntil(finished, client) }
        try {
            work()
        } finally {
            finished.countDown()
            beating.join()
        }
    }

    private fun beatUntil(finished: CountDownLatch, client: SseClient) {
        while (
            !finished.await(interval.toMillis(), TimeUnit.MILLISECONDS) && !client.terminated()
        ) {
            client.sendComment("")
        }
    }
}
