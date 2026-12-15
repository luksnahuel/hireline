package hireline.platform.embeddings.jooq

import hireline.platform.embeddings.Embedding
import org.jooq.Converter
import org.jooq.exception.DataTypeException
import org.postgresql.util.PGobject

class EmbeddingConverter : Converter<Any, Embedding> {
    override fun from(databaseObject: Any?): Embedding? {
        if (databaseObject == null) return null
        val raw =
            when (databaseObject) {
                is PGobject -> databaseObject.value ?: return null
                is String -> databaseObject
                else ->
                    throw DataTypeException(
                        "Expected pgvector PGobject or String, got ${databaseObject.javaClass.name}",
                    )
            }
        return parse(raw)
    }

    override fun to(userObject: Embedding?): Any? {
        if (userObject == null) return null
        val pgObject = PGobject()
        pgObject.type = VECTOR_TYPE
        pgObject.value = format(userObject)
        return pgObject
    }

    override fun fromType(): Class<Any> = Any::class.java

    override fun toType(): Class<Embedding> = Embedding::class.java

    internal fun format(embedding: Embedding): String =
        embedding.toFloatList().joinToString(separator = ",", prefix = "[", postfix = "]")

    private fun parse(raw: String): Embedding {
        val trimmed = raw.trim()
        if (trimmed.length < 2 || !trimmed.startsWith('[') || !trimmed.endsWith(']')) {
            throw malformed(raw)
        }
        val body = trimmed.substring(1, trimmed.length - 1).trim()
        if (body.isEmpty()) {
            throw malformed(raw)
        }
        val parts = body.split(',')
        val values = FloatArray(parts.size)
        for (index in parts.indices) {
            val token = parts[index].trim()
            val number = token.toFloatOrNull() ?: throw malformed(raw)
            if (!number.isFinite()) throw malformed(raw)
            values[index] = number
        }
        return try {
            Embedding(values)
        } catch (e: IllegalArgumentException) {
            throw malformed(raw, e)
        }
    }

    private fun malformed(raw: String, cause: Throwable? = null): DataTypeException =
        DataTypeException("Malformed pgvector value: '${snippetOf(raw)}'", cause)

    private fun snippetOf(raw: String): String {
        val singleLine = raw.replace(LINE_BREAKS, " ")
        if (singleLine.length <= MAX_SNIPPET_LENGTH) return singleLine
        return singleLine.take(MAX_SNIPPET_LENGTH - ELLIPSIS.length) + ELLIPSIS
    }

    companion object {
        private const val VECTOR_TYPE = "vector"
        private const val MAX_SNIPPET_LENGTH = 120
        private const val ELLIPSIS = "..."
        private val LINE_BREAKS = Regex("""[\r\n]+""")
    }
}
