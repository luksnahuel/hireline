package hireline.webapi

import hireline.core.sharedkernel.DomainError
import hireline.platform.bus.Bus
import io.javalin.Javalin
import javax.sql.DataSource

fun createWebApp(dataSource: DataSource, bus: Bus, onStopped: () -> Unit): Javalin =
    Javalin.create { config ->
        config.jsonMapper(KotlinxJsonMapper)
        config.events.serverStopped { onStopped() }
        config.routes.get("/health") { ctx -> health(ctx, dataSource) }
        config.routes.post("/conversations") { ctx -> startConversation(ctx, bus) }
        config.routes.get("/conversations/{id}") { ctx -> getConversation(ctx, bus) }
        config.routes.post("/conversations/{id}/messages") { ctx -> sendMessage(ctx, bus) }
        config.routes.exception(DomainError::class.java) { error, ctx ->
            respondWithError(error, ctx)
        }
        config.routes.exception(NotAcceptableError::class.java) { error, ctx ->
            respondWithError(error, ctx)
        }
    }
