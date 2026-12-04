package hireline

import io.javalin.Javalin
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class FakeLlmProvider {
    private val answers = ConcurrentLinkedQueue<List<String>>()
    private val requests = CopyOnWriteArrayList<ProviderRequest>()
    private val server = Javalin.create { config ->
        config.routes.post("/v1/chat/completions") { ctx -> complete(ctx) }
    }

    val baseUrl: String
        get() = "http://localhost:${server.port()}/v1"

    val lastRequest: ProviderRequest
        get() = requests.last()

    val requestCount: Int
        get() = requests.size

    fun start() {
        server.start(0)
    }

    fun stop() {
        server.stop()
    }

    fun willAnswer(vararg tokens: String) {
        answers += tokens.toList()
    }

    fun forgetEverything() {
        answers.clear()
        requests.clear()
    }

    private fun complete(ctx: Context) {
        if (ctx.header("Authorization") != "Bearer $API_KEY") {
            ctx.status(HttpStatus.UNAUTHORIZED)
            return
        }
        requests += json.decodeFromString(ProviderRequest.serializer(), ctx.body())
        val tokens = answers.poll() ?: throw IllegalStateException("No answer queued")
        val events = listOf(openingChunk()) + tokens.map(::contentChunk) + closingChunk() + "[DONE]"
        ctx.contentType("text/event-stream")
        val body = ctx.res().outputStream
        for (event in events) {
            body.write("data: $event\n\n".toByteArray())
            body.flush()
        }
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

    companion object {
        const val API_KEY = "test-api-key"
    }
}

@Serializable
class ProviderRequest(val model: String, val stream: Boolean, val messages: List<ProviderMessage>)

@Serializable data class ProviderMessage(val role: String, val content: String)

private val json = Json { ignoreUnknownKeys = true }
