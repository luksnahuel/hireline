package hireline.platform.llm

interface ChatClient {
    fun stream(messages: List<ChatMessage>): TokenStream
}
