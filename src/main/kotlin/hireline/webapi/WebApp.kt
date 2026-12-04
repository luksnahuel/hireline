package hireline.webapi

import hireline.core.sharedkernel.DomainError
import hireline.platform.bus.Bus
import io.javalin.Javalin
import io.javalin.http.HttpStatus
import javax.sql.DataSource

fun createWebApp(dataSource: DataSource, bus: Bus, onStopped: () -> Unit): Javalin =
    Javalin.create { config ->
        config.jsonMapper(KotlinxJsonMapper)
        config.events.serverStopped { onStopped() }
        config.routes.get("/health") { ctx -> health(ctx, dataSource) }
        ConversationsController(bus).registerRoutes(config.routes)
        config.routes.exception(DomainError::class.java) { error, ctx ->
            respondWithError(ctx, statusOf(error), error)
        }
        config.routes.exception(MalformedBodyError::class.java) { error, ctx ->
            respondWithError(ctx, HttpStatus.BAD_REQUEST, error)
        }
        config.routes.exception(NotAcceptableError::class.java) { error, ctx ->
            respondWithError(ctx, HttpStatus.NOT_ACCEPTABLE, error)
        }
    }
