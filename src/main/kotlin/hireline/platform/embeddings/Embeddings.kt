package hireline.platform.embeddings

interface Embeddings {
    fun embed(texts: List<String>): EmbeddingsResult
}
