package hireline.platform.llm.chatcompletions

import kotlinx.serialization.Serializable

@Serializable
internal class ChatCompletionChunk(val choices: List<Choice>) {
    fun content(): String? = choices.firstOrNull()?.delta?.content?.takeIf { it.isNotEmpty() }

    @Serializable class Choice(val delta: Delta)

    @Serializable class Delta(val content: String? = null)
}
