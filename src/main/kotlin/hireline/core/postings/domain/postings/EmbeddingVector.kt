package hireline.core.postings.domain.postings

class EmbeddingVector(values: FloatArray) {
    private val values: FloatArray = values.copyOf()

    init {
        if (this.values.isEmpty()) {
            throw InvalidEmbeddingVectorError("An embedding vector needs at least one dimension")
        }
        this.values.forEachIndexed { index, value ->
            if (!value.isFinite()) {
                throw InvalidEmbeddingVectorError(
                    "Embedding vector value at index $index is not finite: $value",
                )
            }
        }
    }

    val dimensions: Int
        get() = values.size

    fun toFloatList(): List<Float> = values.toList()

    fun toFloatArray(): FloatArray = values.copyOf()

    override fun equals(other: Any?) =
        other is EmbeddingVector && values.contentEquals(other.values)

    override fun hashCode() = values.contentHashCode()

    override fun toString() = "EmbeddingVector(dimensions=$dimensions)"
}
