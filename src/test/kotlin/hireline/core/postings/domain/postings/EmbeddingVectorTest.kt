package hireline.core.postings.domain.postings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class EmbeddingVectorTest {
    @Test
    fun `stores finite floats and exposes dimensions and float list`() {
        val vector = EmbeddingVector(floatArrayOf(0.12f, -0.5f, 3.0e-7f))

        assertEquals(3, vector.dimensions)
        assertEquals(listOf(0.12f, -0.5f, 3.0e-7f), vector.toFloatList())
    }

    @Test
    fun `rejects an empty float array with InvalidEmbeddingVectorError`() {
        assertThrows<InvalidEmbeddingVectorError> { EmbeddingVector(FloatArray(0)) }
    }

    @ParameterizedTest(name = "rejects non-finite value {0}")
    @MethodSource("nonFiniteValues")
    fun `rejects vectors containing non-finite values with InvalidEmbeddingVectorError`(
        badValue: Float,
    ) {
        assertThrows<InvalidEmbeddingVectorError> {
            EmbeddingVector(floatArrayOf(0.5f, badValue, -0.25f))
        }
    }

    @Test
    fun `defensively copies the source array so caller mutations do not leak`() {
        val source = floatArrayOf(0.12f, -0.5f, 3.0e-7f)
        val vector = EmbeddingVector(source)

        source[0] = 99.0f

        assertEquals(listOf(0.12f, -0.5f, 3.0e-7f), vector.toFloatList())
    }

    @Test
    fun `compares vectors by value and matches hashCode`() {
        val first = EmbeddingVector(floatArrayOf(0.12f, -0.5f, 3.0e-7f))
        val equalCopy = EmbeddingVector(floatArrayOf(0.12f, -0.5f, 3.0e-7f))
        val different = EmbeddingVector(floatArrayOf(0.12f, 0.5f, 3.0e-7f))

        assertEquals(first, equalCopy)
        assertEquals(first.hashCode(), equalCopy.hashCode())
        assertNotEquals(first, different)
    }

    @Test
    fun `toString reports dimension count without exposing vector floats`() {
        val vector = EmbeddingVector(FloatArray(1024) { index -> (index + 1) * 0.001f })

        val formatted = vector.toString()

        assertEquals("EmbeddingVector(dimensions=1024)", formatted)
        assertFalse(formatted.contains("0.001"))
    }

    companion object {
        @JvmStatic
        fun nonFiniteValues() =
            listOf(
                Named.of("NaN", Float.NaN),
                Named.of("+Infinity", Float.POSITIVE_INFINITY),
                Named.of("-Infinity", Float.NEGATIVE_INFINITY),
            )
    }
}
