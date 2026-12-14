package hireline.platform.llm.chatcompletions

import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.TokenStream
import java.io.IOException
import java.io.InputStream
import kotlinx.serialization.json.Json

internal class EventStreamTokens(private val body: InputStream) : TokenStream {
    private val reader = body.bufferedReader()
    private var hasContent = false
    private var ended = false

    override fun nextToken(): String? {
        while (!ended) {
            val line =
                readNextLine()
                    ?: throw LlmIncompleteAnswerError(
                        "The LLM provider's stream ended before its end-of-stream marker",
                    )
            val data = dataOf(line) ?: continue
            if (data == END_OF_STREAM) {
                ended = true
                if (!hasContent) {
                    throw LlmIncompleteAnswerError("The LLM provider returned an empty answer")
                }
            } else {
                val token = contentOf(data)
                if (token != null) {
                    if (token.isNotBlank()) hasContent = true
                    return token
                }
            }
        }
        return null
    }

    override fun close() = body.close()

    private fun readNextLine(): String? =
        try {
            reader.readLine()
        } catch (e: IOException) {
            throw LlmIncompleteAnswerError("The LLM provider's stream was interrupted", e)
        }

    private fun dataOf(line: String): String? =
        if (line.startsWith("data:")) line.removePrefix("data:").removePrefix(" ") else null

    private fun contentOf(data: String): String? =
        json.decodeFromString<ChatCompletionChunk>(data).content()

    companion object {
        private const val END_OF_STREAM = "[DONE]"
        private val json = Json { ignoreUnknownKeys = true }
    }
}
