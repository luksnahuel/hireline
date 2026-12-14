package hireline.webapi

import hireline.core.sharedkernel.DomainError
import hireline.core.sharedkernel.NotFoundError
import hireline.platform.llm.LlmError
import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.LlmProviderError
import hireline.platform.llm.LlmRateLimitedError
import hireline.platform.llm.LlmTimeoutError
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
        routes.exception(LlmError::class.java) { error, ctx ->
            log.warn("LLM error on {} {}: {}", ctx.method(), ctx.path(), error.javaClass.simpleName)
            val mapped = map(error)
            ctx.status(mapped.status).json(mapped.response)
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

    fun responseOf(error: LlmError): ErrorResponse = map(error).response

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

    private fun map(error: LlmError): MappedLlmError {
        val (status, message) =
            when (error) {
                is LlmTimeoutError ->
                    HttpStatus.GATEWAY_TIMEOUT to "The LLM provider didn't answer in time"
                is LlmRateLimitedError ->
                    HttpStatus.SERVICE_UNAVAILABLE to "The LLM provider is temporarily rate limited"
                is LlmIncompleteAnswerError ->
                    HttpStatus.BAD_GATEWAY to
                        (error.message ?: "The LLM provider returned an incomplete answer")
                is LlmProviderError -> HttpStatus.BAD_GATEWAY to "The LLM provider failed"
                else -> HttpStatus.BAD_GATEWAY to "The LLM provider failed"
            }
        return MappedLlmError(status, ErrorResponse(error.javaClass.simpleName, message))
    }

    private class MappedLlmError(val status: HttpStatus, val response: ErrorResponse)

    private val log = LoggerFactory.getLogger(ErrorResponder::class.java)
}
