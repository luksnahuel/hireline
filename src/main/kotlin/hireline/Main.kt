package hireline

import hireline.core.chat.app.GetConversation
import hireline.core.chat.app.SendMessage
import hireline.core.chat.app.SendMessageHandler
import hireline.core.chat.app.StartConversation
import hireline.core.chat.app.StartConversationHandler
import hireline.core.chat.infrastructure.ChatClientLanguageModel
import hireline.core.chat.infrastructure.GetConversationHandler
import hireline.core.chat.infrastructure.JooqConversations
import hireline.core.chat.infrastructure.JooqMessages
import hireline.platform.Settings
import hireline.platform.bus.Bus
import hireline.platform.createDataSource
import hireline.platform.createDslContext
import hireline.platform.llm.ChatCompletionsClient
import hireline.platform.runMigrations
import hireline.platform.waitForDatabase
import hireline.webapi.createWebApp
import io.javalin.Javalin
import java.time.Clock
import kotlin.system.exitProcess
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("hireline.Main")

fun main() {
    try {
        start(Settings.fromEnv(), Clock.systemUTC())
    } catch (e: Exception) {
        log.error("Startup failed", e)
        exitProcess(1)
    }
}

fun start(settings: Settings, clock: Clock): Javalin {
    log.info("Starting with {}", settings)
    val dataSource = createDataSource(settings.database)
    waitForDatabase(dataSource)
    runMigrations(dataSource)
    val database = createDslContext(dataSource)

    val conversations = JooqConversations(database)
    val messages = JooqMessages(database)
    val chatClient = ChatCompletionsClient(settings.llm)
    val llm = ChatClientLanguageModel(chatClient)

    val bus = Bus()
    bus.register(StartConversation::class, StartConversationHandler(conversations, clock))
    bus.register(SendMessage::class, SendMessageHandler(conversations, messages, llm, clock))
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
