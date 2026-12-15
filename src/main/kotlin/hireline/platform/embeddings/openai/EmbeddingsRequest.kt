package hireline.platform.embeddings.openai

import kotlinx.serialization.Serializable

@Serializable internal class EmbeddingsRequest(val model: String, val input: List<String>)
