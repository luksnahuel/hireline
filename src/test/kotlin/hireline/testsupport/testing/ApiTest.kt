package hireline.testsupport.testing

import hireline.HirelineApp
import hireline.platform.embeddings.openai.EmbeddingSettings
import hireline.platform.llm.chatcompletions.LlmSettings
import hireline.platform.time.Clock
import hireline.startup.DatabaseSettings
import hireline.startup.GetOnBoardSettings
import hireline.startup.HttpSettings
import hireline.startup.Settings
import hireline.testsupport.core.chat.conversations.ConversationExamples
import hireline.testsupport.core.postings.postings.FakeGetOnBoardServer
import hireline.testsupport.fixtures.JooqRepositoryProvider
import hireline.testsupport.fixtures.RepositoryProvider
import hireline.testsupport.fixtures.ScenarioBuilder
import hireline.testsupport.platform.embeddings.FakeEmbeddingsProvider
import hireline.testsupport.platform.llm.FakeLlmProvider
import java.time.Duration
import org.jooq.DSLContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Timeout

@Tag("slow")
@Timeout(60)
abstract class ApiTest {
    protected val api: HirelineApi
        get() = runtime.api

    protected val baseUrl: String
        get() = "http://localhost:${runtime.app.port()}"

    protected val provider: FakeLlmProvider
        get() = runtime.provider

    protected val embeddingsProvider: FakeEmbeddingsProvider
        get() = runtime.embeddingsProvider

    protected val getOnBoardServer: FakeGetOnBoardServer
        get() = runtime.getOnBoardServer

    protected val repositories: RepositoryProvider
        get() = runtime.repositories

    protected val scenario: ScenarioBuilder
        get() = runtime.scenario

    @BeforeEach
    fun prepareApiTest() {
        Clock.stoppedAt(ConversationExamples.DEFAULT_CREATED_AT)
        TestPostgres.truncateAllTables(runtime.dsl)
        provider.forgetEverything()
        embeddingsProvider.forgetEverything()
        getOnBoardServer.forgetEverything()
    }

    @AfterEach
    fun cleanUpApiTest() {
        provider.forgetEverything()
        embeddingsProvider.forgetEverything()
        getOnBoardServer.forgetEverything()
        TestPostgres.truncateAllTables(runtime.dsl)
        Clock.live()
    }

    private class SharedRuntime {
        val provider = FakeLlmProvider().apply { start() }
        val embeddingsProvider = FakeEmbeddingsProvider().apply { start() }
        val getOnBoardServer = FakeGetOnBoardServer().apply { start() }
        val app =
            HirelineApp.start(
                Settings(
                    database =
                        DatabaseSettings(
                            TestPostgres.jdbcUrl,
                            TestPostgres.username,
                            TestPostgres.password,
                        ),
                    http = HttpSettings(port = 0, heartbeatInterval = Duration.ofMillis(100)),
                    llm =
                        LlmSettings(
                            baseUrl = provider.baseUrl,
                            apiKey = FakeLlmProvider.API_KEY,
                            model = "fake-model",
                            firstByteTimeout = Duration.ofMillis(500),
                            retryWaits = listOf(Duration.ZERO, Duration.ZERO),
                        ),
                    embeddings =
                        EmbeddingSettings(
                            baseUrl = embeddingsProvider.baseUrl,
                            apiKey = FakeEmbeddingsProvider.API_KEY,
                            model = "bge-m3",
                            requestTimeout = Duration.ofMillis(500),
                            retryDelays = listOf(Duration.ZERO, Duration.ZERO),
                        ),
                    getOnBoard =
                        GetOnBoardSettings(
                            baseUrl = getOnBoardServer.baseUrl,
                            perPage = 10,
                            requestTimeout = Duration.ofMillis(500),
                            retryDelays = listOf(Duration.ZERO, Duration.ZERO),
                        ),
                ),
            )
        val api = HirelineApi("http://localhost:${app.port()}")
        val dsl: DSLContext = TestPostgres.dsl()
        val repositories: RepositoryProvider = JooqRepositoryProvider(dsl)
        val scenario = ScenarioBuilder(repositories)

        init {
            Runtime.getRuntime()
                .addShutdownHook(
                    Thread {
                        app.stop()
                        provider.stop()
                        embeddingsProvider.stop()
                        getOnBoardServer.stop()
                    },
                )
        }
    }

    companion object {
        private val runtime: SharedRuntime by lazy { SharedRuntime() }
    }
}
