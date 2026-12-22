package hireline.core.postings.app.postings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SearchPostingsTest {
    @Test
    fun `describes itself by question length so logs never carry the question`() {
        val query = SearchPostings("Which remote Kotlin roles are there?")

        assertEquals("SearchPostings(questionLength=36)", query.toString())
    }
}
