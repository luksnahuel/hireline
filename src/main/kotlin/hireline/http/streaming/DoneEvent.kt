package hireline.http.streaming

import kotlinx.serialization.Serializable

@Serializable class DoneEvent(val messageId: String)
