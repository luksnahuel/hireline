package hireline.testsupport.platform.llm

import io.javalin.Javalin
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import java.io.IOException
import java.io.OutputStream
import java.time.Duration
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class FakeLlmProvider {
    private val responses = ConcurrentLinkedQueue<(Context) -> Unit>()
    private val requests = CopyOnWriteArrayList<ProviderRequest>()
    private val authorizationHeaders = CopyOnWriteArrayList<String?>()
    private val activeLatches = CopyOnWriteArrayList<CountDownLatch>()
    private val server = Javalin.create { config ->
        config.routes.post("/v1/chat/completions") { ctx -> complete(ctx) }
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

    fun willAnswer(vararg tokens: String) {
        val tokenList = tokens.toList()
        responses += { ctx ->
            val events =
                listOf(openingChunk()) + tokenList.map(::contentChunk) + closingChunk() + "[DONE]"
            streamEvents(ctx, events)
        }
    }

    fun willAnswerEmpty() {
        responses += { ctx ->
            val events = listOf(openingChunk(), closingChunk(), "[DONE]")
            streamEvents(ctx, events)
        }
    }

    fun willEndStreamWithoutDoneAfter(vararg tokens: String) {
        val tokenList = tokens.toList()
        responses += { ctx ->
            val events = listOf(openingChunk()) + tokenList.map(::contentChunk)
            streamEvents(ctx, events)
        }
    }

    fun willBreakConnectionAfter(vararg tokens: String) {
        val tokenList = tokens.toList()
        responses += { ctx ->
            ctx.res().setContentLength(TRUNCATED_CONTENT_LENGTH)
            val events = listOf(openingChunk()) + tokenList.map(::contentChunk)
            streamEvents(ctx, events)
        }
    }

    fun willFailWith(status: Int, body: String = "") {
        responses += { ctx ->
            ctx.status(status).contentType("application/json").result(body)
        }
    }

    fun willTimeOut(delay: Duration = Duration.ofSeconds(2)) {
        val cancel = CountDownLatch(1)
        activeLatches += cancel
        responses += { ctx ->
            cancel.await(delay.toMillis(), TimeUnit.MILLISECONDS)
            ctx.status(HttpStatus.GATEWAY_TIMEOUT)
        }
    }

    fun willStreamThenPause(firstToken: String): PausableStream {
        val stream = PausableStream()
        activeLatches += stream.releaseLatch
        responses += { ctx ->
            ctx.contentType("text/event-stream")
            val body = ctx.res().outputStream
            try {
                writeEvent(body, openingChunk())
                writeEvent(body, contentChunk(firstToken))
                while (!stream.releaseLatch.await(20, TimeUnit.MILLISECONDS)) {
                    body.write(":\n\n".toByteArray())
                    body.flush()
                }
                writeEvent(body, closingChunk())
                writeEvent(body, "[DONE]")
            } catch (_: IOException) {
                stream.markAborted()
            }
        }
        return stream
    }

    fun forgetEverything() {
        releaseAllPending()
        responses.clear()
        requests.clear()
        authorizationHeaders.clear()
    }

    private fun complete(ctx: Context) {
        val auth = ctx.header("Authorization")
        authorizationHeaders += auth
        if (auth != "Bearer $API_KEY") {
            ctx.status(HttpStatus.UNAUTHORIZED)
            return
        }
        requests += json.decodeFromString(ProviderRequest.serializer(), ctx.body())
        val respond = responses.poll() ?: throw IllegalStateException("No answer queued")
        respond(ctx)
    }

    private fun streamEvents(ctx: Context, events: List<String>) {
        ctx.contentType("text/event-stream")
        val body = ctx.res().outputStream
        for (event in events) {
            writeEvent(body, event)
        }
    }

    private fun writeEvent(body: OutputStream, data: String) {
        body.write("data: $data\n\n".toByteArray())
        body.flush()
    }

    private fun releaseAllPending() {
        for (latch in activeLatches) {
            latch.countDown()
        }
        activeLatches.clear()
    }

    private fun openingChunk() =
        chunk(
            buildJsonObject {
                put("role", "assistant")
                put("content", "")
            },
            finishReason = null,
        )

    private fun contentChunk(token: String) =
        chunk(buildJsonObject { put("content", token) }, finishReason = null)

    private fun closingChunk() = chunk(JsonObject(emptyMap()), finishReason = "stop")

    private fun chunk(delta: JsonObject, finishReason: String?): String {
        val chunk = buildJsonObject {
            put("id", "chatcmpl-fake")
            put("object", "chat.completion.chunk")
            put("created", 0)
            put("model", "fake-model")
            putJsonArray("choices") {
                addJsonObject {
                    put("index", 0)
                    put("delta", delta)
                    put("finish_reason", finishReason)
                }
            }
        }
        return chunk.toString()
    }

    class PausableStream {
        internal val releaseLatch = CountDownLatch(1)
        private val abortedLatch = CountDownLatch(1)

        fun awaitAbort(timeout: Duration = Duration.ofSeconds(5)): Boolean =
            abortedLatch.await(timeout.toMillis(), TimeUnit.MILLISECONDS)

        fun release() = releaseLatch.countDown()

        internal fun markAborted() = abortedLatch.countDown()
    }

    @Serializable
    class ProviderRequest(
        val model: String,
        val stream: Boolean,
        val messages: List<ProviderMessage>,
    )

    @Serializable data class ProviderMessage(val role: String, val content: String)

    companion object {
        const val API_KEY = "test-api-key"
        private const val TRUNCATED_CONTENT_LENGTH = 1_000_000
        private val json = Json { ignoreUnknownKeys = true }
    }
}
