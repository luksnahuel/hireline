package hireline.testsupport.core.postings.postings

import io.javalin.Javalin
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import java.time.Duration
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class FakeGetOnBoardServer {
    private val responses = ConcurrentLinkedQueue<(Context) -> Unit>()
    private val requests = CopyOnWriteArrayList<RecordedRequest>()
    private val activeLatches = CopyOnWriteArrayList<CountDownLatch>()
    private val server = Javalin.create { config ->
        config.routes.get("/api/v0/categories/{category}/jobs") { ctx -> handleJobs(ctx) }
    }

    val baseUrl: String
        get() = "http://localhost:${server.port()}"

    val recordedRequests: List<RecordedRequest>
        get() = requests.toList()

    fun start() {
        server.start(0)
    }

    fun stop() {
        releaseAllPending()
        server.stop()
    }

    fun willReturnPage(
        jobs: List<JsonObject>,
        page: Int = 1,
        perPage: Int = 100,
        totalPages: Int = page,
    ) {
        val payload = buildJsonObject {
            putJsonArray("data") {
                for (job in jobs) {
                    add(job)
                }
            }
            putJsonObject("meta") {
                put("page", page)
                put("per_page", perPage)
                put("total_pages", totalPages)
            }
        }
            .toString()
        willReturnRaw(payload)
    }

    fun willReturnRaw(body: String) {
        responses += { ctx ->
            ctx.status(HttpStatus.OK).contentType("application/json").result(body)
        }
    }

    fun willFailWith(status: Int, body: String = "") {
        responses += { ctx -> ctx.status(status).contentType("application/json").result(body) }
    }

    fun willTimeOut(delay: Duration = Duration.ofSeconds(2)) {
        val cancel = CountDownLatch(1)
        activeLatches += cancel
        responses += { ctx ->
            cancel.await(delay.toMillis(), TimeUnit.MILLISECONDS)
            ctx.status(HttpStatus.GATEWAY_TIMEOUT)
        }
    }

    fun willDropConnection() {
        responses += { ctx ->
            ctx.contentType("application/json")
            ctx.res().setContentLength(TRUNCATED_CONTENT_LENGTH)
            ctx.res().outputStream.apply {
                write("""{"data":[""".toByteArray())
                flush()
            }
        }
    }

    fun forgetEverything() {
        releaseAllPending()
        responses.clear()
        requests.clear()
    }

    private fun handleJobs(ctx: Context) {
        requests +=
            RecordedRequest(
                category = ctx.pathParam("category"),
                page = ctx.queryParam("page")?.toIntOrNull(),
                perPage = ctx.queryParam("per_page")?.toIntOrNull(),
                expand = ctx.queryParams("expand[]"),
            )
        val respond = responses.poll() ?: throw IllegalStateException("No response queued")
        respond(ctx)
    }

    private fun releaseAllPending() {
        for (latch in activeLatches) {
            latch.countDown()
        }
        activeLatches.clear()
    }

    data class RecordedRequest(
        val category: String,
        val page: Int?,
        val perPage: Int?,
        val expand: List<String>,
    )

    companion object {
        private const val TRUNCATED_CONTENT_LENGTH = 1_000_000
    }
}
