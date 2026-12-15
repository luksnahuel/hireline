package hireline.platform.embeddings.jooq

import hireline.infrastructure.jooq.generated.Tables.POSTING_CHUNKS
import hireline.platform.embeddings.Embedding
import hireline.testsupport.testing.DbTest
import org.jooq.impl.DSL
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

    companion object {
        private val VECTOR_TYPE = POSTING_CHUNKS.EMBEDDING.dataType.nullable(true)
    }
}
