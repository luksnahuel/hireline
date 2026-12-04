package hireline.platform.llm

interface TokenStream : AutoCloseable {
    fun nextToken(): String?

    override fun close()
}
