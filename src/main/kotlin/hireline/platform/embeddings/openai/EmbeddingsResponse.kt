package hireline.platform.embeddings.openai

import kotlinx.serialization.Serializable

@Serializable
internal class EmbeddingsResponse(val data: List<Item>) {
    @Serializable class Item(val index: Int, val embedding: List<Float>)
}
