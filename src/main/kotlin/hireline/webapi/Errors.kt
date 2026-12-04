package hireline.webapi

import hireline.core.sharedkernel.DomainError
import hireline.core.sharedkernel.NotFoundError
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import kotlinx.serialization.Serializable

@Serializable class ErrorResponse(val error: String, val message: String)

fun respondWithError(error: DomainError, ctx: Context) {
    ctx.status(statusOf(error))
        .json(ErrorResponse(error = error.javaClass.simpleName, message = error.message))
}

private fun statusOf(error: DomainError) =
    when (error) {
        is NotFoundError -> HttpStatus.NOT_FOUND
        else -> HttpStatus.BAD_REQUEST
    }
