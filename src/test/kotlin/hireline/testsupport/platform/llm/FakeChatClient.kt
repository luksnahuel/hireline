package hireline.testsupport.platform.llm

import hireline.platform.errors.UpstreamError
import hireline.platform.llm.ChatClient
import hireline.platform.llm.ChatMessage
import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.TokenStream

class FakeChatClient : ChatClient {
    private val responses = ArrayDeque<() -> TokenStream>()
    private val recordedPrompts = mutableListOf<List<ChatMessage>>()
    private val openedStreams = mutableListOf<FakeTokenStream>()

    val prompts: List<List<ChatMessage>>
        get() = recordedPrompts.toList()

    val lastPrompt: List<ChatMessage>
        get() = recordedPrompts.last()

    val lastStreamClosed: Boolean
        get() = openedStreams.last().closed

    fun willAnswer(vararg tokens: String) {
        val tokenList = tokens.toList()
        responses.addLast { FakeTokenStream(tokenList).also(openedStreams::add) }
    }

    fun willFail(error: UpstreamError) {
        responses.addLast { throw error }
    }

    fun willFailMidStream(
        vararg tokensBeforeFailure: String,
        error: UpstreamError = LlmIncompleteAnswerError(),
    ) {
        val tokenList = tokensBeforeFailure.toList()
        responses.addLast {
            FakeTokenStream(tokenList, failureAfterTokens = error).also(openedStreams::add)
        }
    }

    fun reset() {
        responses.clear()
        recordedPrompts.clear()
        openedStreams.clear()
    }

    override fun stream(messages: List<ChatMessage>): TokenStream {
        recordedPrompts += messages
        val next =
            responses.removeFirstOrNull()
                ?: throw IllegalStateException("No response staged in FakeChatClient")
        return next()
    }

    private class FakeTokenStream(
        tokens: List<String>,
        private val failureAfterTokens: UpstreamError? = null,
    ) : TokenStream {
        private val iterator = tokens.iterator()
        var closed = false
            private set

        override fun nextToken(): String? {
            if (iterator.hasNext()) return iterator.next()
            if (failureAfterTokens != null) throw failureAfterTokens
            return null
        }

        override fun close() {
            closed = true
        }
    }
}
