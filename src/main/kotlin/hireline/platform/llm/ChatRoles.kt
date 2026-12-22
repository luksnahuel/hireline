package hireline.platform.llm

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ChatRoles {
    @SerialName("user") User,
    @SerialName("assistant") Assistant,
    @SerialName("system") System,
}
