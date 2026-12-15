package hireline.testsupport.platform.embeddings

import io.javalin.Javalin
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import java.time.Duration
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class FakeEmbeddingsProvider {
    private val responses = ConcurrentLinkedQueue<(Context) -> Unit>()
    private val requests = CopyOnWriteArrayList<ProviderRequest>()
    private val authorizationHeaders = CopyOnWriteArrayList<String?>()
    private val activeLatches = CopyOnWriteArrayList<CountDownLatch>()
    private val server = Javalin.create { config ->
        config.routes.post("/v1/embeddings") { ctx -> handleEmbed(ctx) }
    }

    val baseUrl: String
        get() = "http://localhost:${server.port()}/v1"

    val lastRequest: ProviderRequest
        get() = requests.last()

    val lastAuthorizationHeader: String?
        get() = authorizationHeaders.last()

    val recordedRequests: List<ProviderRequest>
        get() = requests.toList()

    fun start() {
        server.start(0)
    }

    fun stop() {
        releaseAllPending()
        server.stop()
    }

    fun willReturn(vectors: List<List<Float>>) {
        willReturnIndexed(vectors.mapIndexed { index, values -> index to values })
    }

    fun willReturnIndexed(items: List<Pair<Int, List<Float>>>) {
        val payload = buildJsonObject {
            put("object", "list")
            put("model", "provider-reported-model")
            putJsonArray("data") {
                for ((index, values) in items) {
                    addJsonObject {
                        put("object", "embedding")
                        put("index", index)
                        putJsonArray("embedding") {
                            for (value in values) {
                                add(value)
                            }
                        }
                    }
                }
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
        authorizationHeaders.clear()
    }

    private fun handleEmbed(ctx: Context) {
        val auth = ctx.header("Authorization")
        authorizationHeaders += auth
        if (auth != "Bearer $API_KEY") {
            ctx.status(HttpStatus.UNAUTHORIZED)
                .contentType("application/json")
                .result("""{"error":{"message":"Invalid API key"}}""")
            return
        }
        requests += json.decodeFromString(ProviderRequest.serializer(), ctx.body())
        val respond = responses.poll() ?: throw IllegalStateException("No response queued")
        respond(ctx)
    }

    private fun releaseAllPending() {
        for (latch in activeLatches) {
            latch.countDown()
        }
        activeLatches.clear()
    }

    @Serializable class ProviderRequest(val model: String, val input: List<String>)

    companion object {
        const val API_KEY = "test-embeddings-api-key"
        private const val TRUNCATED_CONTENT_LENGTH = 1_000_000
        private val json = Json { ignoreUnknownKeys = true }
    }
}
