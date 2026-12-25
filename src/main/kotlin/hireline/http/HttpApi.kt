package hireline.http

import hireline.http.controllers.ConversationsController
import hireline.http.controllers.HealthController
import hireline.http.controllers.PostingsController
import hireline.http.errors.ErrorResponder
import hireline.http.json.KotlinxJsonMapper
import hireline.http.streaming.AnswerSseStreamer
import hireline.http.streaming.SseHeartbeat
import hireline.platform.bus.Bus
import io.javalin.Javalin
import java.time.Duration
import javax.sql.DataSource

class HttpApi(
    dataSource: DataSource,
    bus: Bus,
    heartbeatInterval: Duration = DEFAULT_HEARTBEAT_INTERVAL,
    onStopped: () -> Unit = {},
) {
    private val errorResponder = ErrorResponder()
    private val javalin: Javalin = Javalin.create { config ->
        config.jsonMapper(KotlinxJsonMapper)
        config.events.serverStopped { onStopped() }
        HealthController(dataSource).registerRoutes(config.routes)
        val answerStreamer = AnswerSseStreamer(errorResponder, SseHeartbeat(heartbeatInterval))
        ConversationsController(bus, answerStreamer).registerRoutes(config.routes)
        PostingsController(bus).registerRoutes(config.routes)
        errorResponder.registerExceptions(config.routes)
    }

    fun start(port: Int): HttpApi {
        javalin.start(port)
        return this
    }

    fun port(): Int = javalin.port()

    fun stop() {
        javalin.stop()
    }

    companion object {
        val DEFAULT_HEARTBEAT_INTERVAL: Duration = Duration.ofSeconds(15)
    }
}
