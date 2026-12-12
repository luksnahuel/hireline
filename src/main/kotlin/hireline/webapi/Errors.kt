package hireline.webapi

import hireline.core.sharedkernel.DomainError
import hireline.core.sharedkernel.NotFoundError
import hireline.platform.llm.LlmError
import hireline.platform.llm.LlmIncompleteAnswerError
import hireline.platform.llm.LlmProviderError
import hireline.platform.llm.LlmRateLimitedError
import hireline.platform.llm.LlmTimeoutError
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import kotlinx.serialization.Serializable

@Serializable class ErrorResponse(val error: String, val message: String)

fun respondWithError(ctx: Context, status: HttpStatus, error: Exception) {
    ctx.status(status)
        .json(ErrorResponse(error = error.javaClass.simpleName, message = error.message.orEmpty()))
}

fun statusOf(error: DomainError) =
    when (error) {
        is NotFoundError -> HttpStatus.NOT_FOUND
        else -> HttpStatus.BAD_REQUEST
    }

fun statusOf(error: LlmError) =
    when (error) {
        is LlmTimeoutError -> HttpStatus.GATEWAY_TIMEOUT
        is LlmRateLimitedError -> HttpStatus.SERVICE_UNAVAILABLE
        is LlmProviderError,
        is LlmIncompleteAnswerError -> HttpStatus.BAD_GATEWAY
        else -> HttpStatus.BAD_GATEWAY
    }

fun errorResponseOf(error: LlmError) =
    ErrorResponse(
        error = error.javaClass.simpleName,
        message =
            when (error) {
                is LlmTimeoutError -> "The LLM provider didn't answer in time"
                is LlmRateLimitedError -> "The LLM provider is temporarily rate limited"
                is LlmIncompleteAnswerError ->
                    error.message ?: "The LLM provider returned an incomplete answer"
                else -> "The LLM provider failed"
            },
    )
