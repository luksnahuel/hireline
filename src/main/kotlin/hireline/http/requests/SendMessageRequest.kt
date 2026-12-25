package hireline.http.requests

import kotlinx.serialization.Serializable

@Serializable class SendMessageRequest(val text: String)
