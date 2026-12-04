package hireline

import hireline.core.chat.app.GetConversation
import hireline.core.chat.app.SendMessage
import hireline.core.chat.app.SendMessageHandler
import hireline.core.chat.app.StartConversation
import hireline.core.chat.app.StartConversationHandler
import hireline.core.chat.infrastructure.ChatCompletionsLanguageModel
import hireline.core.chat.infrastructure.GetConversationHandler
import hireline.core.chat.infrastructure.JooqConversationRepository
import hireline.platform.Bus
import hireline.platform.Config
import hireline.platform.createDataSource
import hireline.platform.createDslContext
import hireline.platform.runMigrations
import hireline.platform.waitForDatabase
import hireline.webapi.createWebApp
import io.javalin.Javalin
import java.net.http.HttpClient
import kotlin.system.exitProcess
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("hireline.Main")

fun main() {
    try {
        start(Config.fromEnv())
    } catch (e: Exception) {
        log.error("Startup failed", e)
        exitProcess(1)
    }
}

fun start(config: Config): Javalin {
    log.info("Starting with {}", config)
    val dataSource = createDataSource(config)
    waitForDatabase(dataSource)
    runMigrations(dataSource)
    val database = createDslContext(dataSource)
    val httpClient = HttpClient.newHttpClient()

    val conversations = JooqConversationRepository(database)
    val llm =
        ChatCompletionsLanguageModel(
            httpClient,
            config.llmBaseUrl,
            config.llmApiKey,
            config.llmModel,
        )

    val bus = Bus()
    bus.registerCommand(StartConversation::class, StartConversationHandler(conversations)::handle)
    bus.registerCommand(SendMessage::class, SendMessageHandler(conversations, llm)::handle)
    bus.registerQuery(GetConversation::class, GetConversationHandler(database)::handle)

    return createWebApp(dataSource, bus).start(config.httpPort)
}
