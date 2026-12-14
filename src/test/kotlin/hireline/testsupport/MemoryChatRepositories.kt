package hireline.testsupport

class MemoryChatRepositories : ChatRepositories {
    override val conversations = MemoryConversations()
    override val messages = MemoryMessages()
}
