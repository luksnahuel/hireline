package hireline.webapi

import hireline.core.sharedkernel.DomainError
import hireline.platform.bus.Bus
import hireline.platform.llm.LlmError
import io.javalin.Javalin
import io.javalin.http.HttpStatus
import javax.sql.DataSource
import org.slf4j.LoggerFactory

fun createWebApp(dataSource: DataSource, bus: Bus, onStopped: () -> Unit): Javalin =
    Javalin.create { config ->
        config.jsonMapper(KotlinxJsonMapper)
        config.events.serverStopped { onStopped() }
        HealthController(dataSource).registerRoutes(config.routes)
        ConversationsController(bus).registerRoutes(config.routes)
        config.routes.exception(DomainError::class.java) { error, ctx ->
            respondWithError(ctx, statusOf(error), error)
        }
        config.routes.exception(LlmError::class.java) { error, ctx ->
            log.warn("LLM error on {} {}: {}", ctx.method(), ctx.path(), error.javaClass.simpleName)
            ctx.status(statusOf(error)).json(errorResponseOf(error))
        }
        config.routes.exception(InvalidBodyError::class.java) { error, ctx ->
            respondWithError(ctx, HttpStatus.BAD_REQUEST, error)
        }
        config.routes.exception(NotAcceptableError::class.java) { error, ctx ->
            respondWithError(ctx, HttpStatus.NOT_ACCEPTABLE, error)
        }
        config.routes.exception(Exception::class.java) { error, ctx ->
            log.error("Unhandled error on {} {}", ctx.method(), ctx.path(), error)
            ctx.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .json(
                    ErrorResponse(
                        error = "InternalServerError",
                        message = "Internal server error",
                    ),
                )
        }
    }

private val log = LoggerFactory.getLogger("hireline.webapi.WebApp")
