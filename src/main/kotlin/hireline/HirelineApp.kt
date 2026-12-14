package hireline

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.StartConversation
import hireline.core.chat.app.messages.Regenerate
import hireline.core.chat.app.messages.SendMessage
import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Messages
import hireline.core.chat.infrastructure.queries.GetConversationHandler
import hireline.core.chat.infrastructure.repositories.JooqConversations
import hireline.core.chat.infrastructure.repositories.JooqMessages
import hireline.platform.bus.Bus
import hireline.platform.llm.ChatClient
import hireline.platform.llm.chatcompletions.ChatCompletionsClient
import hireline.startup.Database
import hireline.startup.Migrations
import hireline.startup.Settings
import hireline.webapi.WebApp
import org.jooq.DSLContext
import org.slf4j.LoggerFactory

class HirelineApp private constructor(private val webApp: WebApp) : AutoCloseable {
    fun port(): Int = webApp.port()

    fun stop() = webApp.stop()

    override fun close() = stop()

    companion object {
        fun start(settings: Settings): HirelineApp {
            log.info("Starting with {}", settings)
            val database = Database(settings.database)
            var chatClient: ChatCompletionsClient? = null
            try {
                database.waitUntilReady()
                Migrations(database.dataSource).run()

                val conversations = JooqConversations(database.dsl)
                val messages = JooqMessages(database.dsl)
                chatClient = ChatCompletionsClient(settings.llm)
                val bus = wireBus(conversations, messages, chatClient, database.dsl)
                val activeChatClient = chatClient

                val webApp =
                    WebApp(
                            dataSource = database.dataSource,
                            bus = bus,
                            heartbeatInterval = settings.http.heartbeatInterval,
                            onStopped = {
                                activeChatClient.close()
                                database.close()
                            },
                        )
                        .start(settings.http.port)
                return HirelineApp(webApp)
            } catch (e: Exception) {
                chatClient?.close()
                database.close()
                throw e
            }
        }

        fun wireBus(
            conversations: Conversations,
            messages: Messages,
            chatClient: ChatClient,
            database: DSLContext,
        ): Bus {
            val bus = Bus()
            bus.register(StartConversation::class, StartConversation.Handler(conversations))
            bus.register(SendMessage::class, SendMessage.Handler(messages, chatClient))
            bus.register(Regenerate::class, Regenerate.Handler(conversations, messages, chatClient))
            bus.register(GetConversation::class, GetConversationHandler(database))
            return bus
        }

        private val log = LoggerFactory.getLogger(HirelineApp::class.java)
    }
}
