package hireline.platform.embeddings

class Embedding(values: FloatArray) {
    private val values: FloatArray = values.copyOf()

    init {
        require(this.values.isNotEmpty()) { "An embedding needs at least one dimension" }
        this.values.forEachIndexed { index, value ->
            require(value.isFinite()) { "Embedding value at index $index is not finite: $value" }
        }
    }

    val dimensions: Int
        get() = values.size

    fun toFloatList(): List<Float> = values.toList()

    fun toFloatArray(): FloatArray = values.copyOf()

    override fun equals(other: Any?) = other is Embedding && values.contentEquals(other.values)

    override fun hashCode() = values.contentHashCode()

    override fun toString() = "Embedding(dimensions=$dimensions)"
}
