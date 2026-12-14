package hireline

import hireline.platform.llm.chatcompletions.LlmSettings
import hireline.platform.time.Clock
import hireline.startup.DatabaseSettings
import hireline.startup.HttpSettings
import hireline.startup.Settings
import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.extension.ExtensionContext
import org.junit.jupiter.api.extension.ParameterContext
import org.junit.jupiter.api.extension.ParameterResolver

class RunningHireline private constructor() : AutoCloseable {
    private val postgres = pgvectorContainer().apply { start() }
    val provider = FakeLlmProvider().apply { start() }
    private val app =
        HirelineApp.start(
            Settings(
                DatabaseSettings(postgres.jdbcUrl, postgres.username, postgres.password),
                HttpSettings(port = 0, heartbeatInterval = Duration.ofMillis(200)),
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

    init {
        Clock.stoppedAt(Instant.parse("2026-01-15T10:00:00Z"))
    }

    override fun close() {
        Clock.live()
        app.stop()
        provider.stop()
        postgres.stop()
    }

    class Extension : ParameterResolver {
        override fun supportsParameter(parameter: ParameterContext, extension: ExtensionContext) =
            parameter.parameter.type == RunningHireline::class.java

        override fun resolveParameter(
            parameter: ParameterContext,
            extension: ExtensionContext,
        ): RunningHireline =
            extension.root
                .getStore(ExtensionContext.Namespace.GLOBAL)
                .computeIfAbsent(
                    RunningHireline::class.java,
                    { RunningHireline() },
                    RunningHireline::class.java,
                )
    }
}
