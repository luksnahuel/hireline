package hireline.core.chat.app.messages

interface ModelAnswer : AutoCloseable {
    fun nextToken(): String?

    override fun close()
}
