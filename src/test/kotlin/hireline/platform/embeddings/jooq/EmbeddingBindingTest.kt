package hireline.platform.embeddings.jooq

import hireline.platform.embeddings.Embedding
import hireline.testsupport.testing.DbTest
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class EmbeddingBindingTest : DbTest() {
    @Test
    fun `round-trips a 3-dimension Embedding with extreme float values through Postgres vector`() {
        val original = Embedding(floatArrayOf(1.0e-7f, -3.4e38f, 0.5f))

        val loaded = dsl.select(DSL.value(original, VECTOR_TYPE)).fetchSingle().value1()

        assertEquals(original, loaded)
    }

    @Test
    fun `round-trips a 1024-dimension Embedding through Postgres vector`() {
        val values =
            FloatArray(1024) { index ->
                when (index) {
                    0 -> -0.0123f
                    1 -> 1.0e-7f
                    2 -> 0.9999f
                    else -> ((index % 19) - 9) * 0.0125f
                }
            }
        val original = Embedding(values)

        val loaded = dsl.select(DSL.value(original, VECTOR_TYPE)).fetchSingle().value1()

        assertEquals(original, loaded)
    }

    @Test
    fun `round-trips SQL NULL through EmbeddingBinding as null`() {
        val loaded = dsl.select(DSL.value(null, VECTOR_TYPE)).fetchSingle().value1()

        assertNull(loaded)
    }

    @Test
    fun `round-trips non-null and null Embeddings using inlined SQL parameters`() {
        val original = Embedding(floatArrayOf(0.25f, -1.5f, 1.0e-7f))

        val loadedValue = dsl.select(DSL.inline(original, VECTOR_TYPE)).fetchSingle().value1()
        val loadedNull = dsl.select(DSL.inline(null, VECTOR_TYPE)).fetchSingle().value1()

        assertEquals(original, loadedValue)
        assertNull(loadedNull)
    }

    companion object {
        private val VECTOR_TYPE = SQLDataType.OTHER.asConvertedDataType(EmbeddingBinding())
    }
}
