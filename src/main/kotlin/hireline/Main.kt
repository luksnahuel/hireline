package hireline

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.StartConversation
import hireline.core.chat.app.messages.Regenerate
import hireline.core.chat.app.messages.SendMessage
import hireline.core.chat.infrastructure.queries.GetConversationHandler
import hireline.core.chat.infrastructure.repositories.JooqConversations
import hireline.core.chat.infrastructure.repositories.JooqMessages
import hireline.platform.bus.Bus
import hireline.platform.llm.chatcompletions.ChatCompletionsClient
import hireline.startup.Settings
import hireline.startup.createDataSource
import hireline.startup.createDslContext
import hireline.startup.runMigrations
import hireline.startup.waitForDatabase
import hireline.webapi.createWebApp
import io.javalin.Javalin
import kotlin.system.exitProcess
import org.slf4j.LoggerFactory

fun main() {
    try {
        start(Settings.fromEnv())
    } catch (e: Exception) {
        log.error("Startup failed", e)
        exitProcess(1)
    }
}

fun start(settings: Settings): Javalin {
    log.info("Starting with {}", settings)
    val dataSource = createDataSource(settings.database)
    waitForDatabase(dataSource)
    runMigrations(dataSource)
    val database = createDslContext(dataSource)

    val conversations = JooqConversations(database)
    val messages = JooqMessages(database)
    val chatClient = ChatCompletionsClient(settings.llm)

    val bus = Bus()
    bus.register(StartConversation::class, StartConversation.Handler(conversations))
    bus.register(SendMessage::class, SendMessage.Handler(messages, chatClient))
    bus.register(Regenerate::class, Regenerate.Handler(conversations, messages, chatClient))
    bus.register(GetConversation::class, GetConversationHandler(database))

    return createWebApp(
            dataSource,
            bus,
            onStopped = {
                chatClient.close()
                dataSource.close()
            },
        )
        .start(settings.http.port)
}

private val log = LoggerFactory.getLogger("hireline.Main")
