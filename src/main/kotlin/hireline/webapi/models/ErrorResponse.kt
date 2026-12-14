package hireline.webapi.models

import kotlinx.serialization.Serializable

@Serializable class ErrorResponse(val error: String, val message: String)
