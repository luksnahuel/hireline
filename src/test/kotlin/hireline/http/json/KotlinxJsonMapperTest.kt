package hireline.http.json

import hireline.http.errors.ErrorResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class KotlinxJsonMapperTest {
    @Test
    fun `serializes an empty list with type-erased Class into an empty JSON array`() {
        val list = emptyList<ErrorResponse>()

        val json = KotlinxJsonMapper.toJsonString(list, list.javaClass)

        assertEquals("[]", json)
    }

    @Test
    fun `serializes a non-empty list of serializable models and nulls with type-erased Class`() {
        val list =
            listOf(
                ErrorResponse("InvalidIdError", "bad id"),
                null,
                ErrorResponse("NotFoundError", "missing"),
            )

        val json = KotlinxJsonMapper.toJsonString(list, list.javaClass)

        assertEquals(
            """[{"error":"InvalidIdError","message":"bad id"},null,{"error":"NotFoundError","message":"missing"}]""",
            json,
        )
    }

    @Test
    fun `round-trips a single serializable model`() {
        val original = ErrorResponse("InvalidBodyError", "malformed")

        val json = KotlinxJsonMapper.toJsonString(original, original.javaClass)
        val decoded =
            KotlinxJsonMapper.fromJsonString<ErrorResponse>(json, ErrorResponse::class.java)

        assertEquals(original.error, decoded.error)
        assertEquals(original.message, decoded.message)
    }
}
