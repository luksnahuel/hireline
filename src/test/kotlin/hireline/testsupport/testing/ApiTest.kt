package hireline.testsupport.testing

import hireline.HirelineApp
import hireline.platform.llm.chatcompletions.LlmSettings
import hireline.platform.time.Clock
import hireline.startup.DatabaseSettings
import hireline.startup.HttpSettings
import hireline.startup.Settings
import hireline.testsupport.core.chat.conversations.ConversationExamples
import hireline.testsupport.fixtures.JooqRepositoryProvider
import hireline.testsupport.fixtures.RepositoryProvider
import hireline.testsupport.fixtures.ScenarioBuilder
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

    protected val provider: FakeLlmProvider
        get() = runtime.provider

    protected val repositories: RepositoryProvider
        get() = runtime.repositories

    protected val scenario: ScenarioBuilder
        get() = runtime.scenario

    @BeforeEach
    fun prepareApiTest() {
        Clock.stoppedAt(ConversationExamples.DEFAULT_CREATED_AT)
        TestPostgres.truncateAllTables(runtime.dsl)
        provider.forgetEverything()
    }

    @AfterEach
    fun cleanUpApiTest() {
        provider.forgetEverything()
        TestPostgres.truncateAllTables(runtime.dsl)
        Clock.live()
    }

    private class SharedRuntime {
        val provider = FakeLlmProvider().apply { start() }
        val app =
            HirelineApp.start(
                Settings(
                    DatabaseSettings(
                        TestPostgres.jdbcUrl,
                        TestPostgres.username,
                        TestPostgres.password,
                    ),
                    HttpSettings(port = 0, heartbeatInterval = Duration.ofMillis(100)),
                    LlmSettings(
                        baseUrl = provider.baseUrl,
                        apiKey = FakeLlmProvider.API_KEY,
                        model = "fake-model",
                        firstByteTimeout = Duration.ofMillis(500),
                        retryWaits = listOf(Duration.ZERO, Duration.ZERO),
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
                    },
                )
        }
    }

    companion object {
        private val runtime: SharedRuntime by lazy { SharedRuntime() }
    }
}
