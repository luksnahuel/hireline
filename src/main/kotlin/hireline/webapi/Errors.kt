package hireline.webapi

import hireline.core.sharedkernel.DomainError
import hireline.core.sharedkernel.NotFoundError
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import kotlinx.serialization.Serializable

@Serializable class ErrorResponse(val error: String, val message: String)

fun respondWithError(error: DomainError, ctx: Context) = respond(ctx, statusOf(error), error)

fun respondWithError(error: NotAcceptableError, ctx: Context) =
    respond(ctx, HttpStatus.NOT_ACCEPTABLE, error)

private fun respond(ctx: Context, status: HttpStatus, error: Exception) {
    ctx.status(status)
        .json(ErrorResponse(error = error.javaClass.simpleName, message = error.message.orEmpty()))
}

private fun statusOf(error: DomainError) =
    when (error) {
        is NotFoundError -> HttpStatus.NOT_FOUND
        else -> HttpStatus.BAD_REQUEST
    }
