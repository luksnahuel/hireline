package hireline.webapi

import hireline.core.sharedkernel.DomainError
import hireline.core.sharedkernel.NotFoundError
import hireline.platform.errors.UpstreamError
import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.errors.UpstreamTimeoutError
import hireline.webapi.models.ErrorResponse
import io.javalin.config.RoutesConfig
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import org.slf4j.LoggerFactory

class ErrorResponder {
    fun registerExceptions(routes: RoutesConfig) {
        routes.exception(DomainError::class.java) { error, ctx ->
            respond(ctx, statusOf(error), error)
        }
        routes.exception(UpstreamError::class.java) { error, ctx ->
            logUpstreamError(ctx, error)
            ctx.status(statusOf(error)).json(responseOf(error))
        }
        routes.exception(InvalidBodyError::class.java) { error, ctx ->
            respond(ctx, HttpStatus.BAD_REQUEST, error)
        }
        routes.exception(NotAcceptableError::class.java) { error, ctx ->
            respond(ctx, HttpStatus.NOT_ACCEPTABLE, error)
        }
        routes.exception(Exception::class.java) { error, ctx ->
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

    fun responseOf(error: UpstreamError): ErrorResponse =
        ErrorResponse(error = error.javaClass.simpleName, message = error.clientMessage)

    private fun logUpstreamError(ctx: Context, error: UpstreamError) {
        log.atWarn()
            .setCause(error.cause)
            .log(
                "Upstream error on {} {}: {} - {}",
                ctx.method(),
                ctx.path(),
                error.javaClass.simpleName,
                error.message,
            )
    }

    private fun respond(ctx: Context, status: HttpStatus, error: Exception) {
        ctx.status(status)
            .json(
                ErrorResponse(
                    error = error.javaClass.simpleName,
                    message = error.message.orEmpty(),
                ),
            )
    }

    private fun statusOf(error: DomainError) =
        when (error) {
            is NotFoundError -> HttpStatus.NOT_FOUND
            else -> HttpStatus.BAD_REQUEST
        }

    private fun statusOf(error: UpstreamError) =
        when (error) {
            is UpstreamTimeoutError -> HttpStatus.GATEWAY_TIMEOUT
            is UpstreamRateLimitedError -> HttpStatus.SERVICE_UNAVAILABLE
            else -> HttpStatus.BAD_GATEWAY
        }

    private val log = LoggerFactory.getLogger(ErrorResponder::class.java)
}
