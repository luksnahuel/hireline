package hireline.platform.embeddings.jooq

import hireline.platform.embeddings.Embedding
import org.jooq.exception.DataTypeException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.postgresql.util.PGobject

class EmbeddingConverterTest {
    @Test
    fun `round-trips an Embedding through PGobject wire format`() {
        val embedding = Embedding(floatArrayOf(0.5f, -1.0f, 2.5e-4f))

        val databaseObject = converter.to(embedding)
        val parsed = converter.from(databaseObject)

        val pgObject = databaseObject as PGobject
        assertEquals("vector", pgObject.type)
        assertEquals("[0.5,-1.0,2.5E-4]", pgObject.value)
        assertEquals(embedding, parsed)
    }

    @Test
    fun `parses a raw pgvector string into an Embedding`() {
        val parsed = converter.from("[0.5,-1,2.5E-4]")

        assertEquals(Embedding(floatArrayOf(0.5f, -1.0f, 2.5e-4f)), parsed)
    }

    @Test
    fun `maps null database values and null embeddings to null`() {
        val nullPgObject = PGobject().apply { type = "vector" }

        assertNull(converter.to(null))
        assertNull(converter.from(null))
        assertNull(converter.from(nullPgObject))
    }

    @ParameterizedTest(name = "rejects {0}")
    @MethodSource("malformedVectors")
    fun `rejects malformed pgvector values with a clear DataTypeException`(raw: String) {
        val error = assertThrows<DataTypeException> { converter.from(raw) }

        assertTrue(error.message!!.contains(raw.trim()), "Expected raw input in: ${error.message}")
    }

    @Test
    fun `truncates very long malformed pgvector strings in DataTypeException messages`() {
        val longMalformed = "[" + "bad,".repeat(60) + "end]"

        val error = assertThrows<DataTypeException> { converter.from(longMalformed) }

        val message = requireNotNull(error.message)
        assertTrue(message.contains("..."), "Expected truncation ellipsis in: $message")
        assertTrue(message.length < 200, "Expected bounded error message, got ${message.length}")
    }

    @Test
    fun `sanitizes line breaks in malformed pgvector DataTypeException snippets`() {
        val multiline = "[1,\nbad\r\nvalue]"

        val error = assertThrows<DataTypeException> { converter.from(multiline) }

        val message = requireNotNull(error.message)
        assertFalse(message.contains('\n'), "Expected single-line message: $message")
        assertFalse(message.contains('\r'), "Expected single-line message: $message")
        assertTrue(message.contains("[1, bad value]"), "Expected sanitized snippet in: $message")
    }

    @Test
    fun `rejects database objects that are neither PGobject nor String with DataTypeException`() {
        assertThrows<DataTypeException> { converter.from(42) }
    }

    private val converter = EmbeddingConverter()

    companion object {
        @JvmStatic
        fun malformedVectors() =
            listOf(
                Named.of("empty string", ""),
                Named.of("whitespace only", "   "),
                Named.of("empty brackets", "[]"),
                Named.of("non-numeric element", "[1,abc]"),
                Named.of("missing brackets", "1,2"),
                Named.of("NaN element", "[1,NaN]"),
                Named.of("+Infinity element", "[1,Infinity]"),
                Named.of("-Infinity element", "[1,-Infinity]"),
            )
    }
}
