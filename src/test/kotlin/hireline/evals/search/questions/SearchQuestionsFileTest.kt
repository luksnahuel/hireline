package hireline.evals.search.questions

import java.nio.file.Path
import kotlin.io.path.readText
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Test

class SearchQuestionsFileTest {
    @Test
    fun `the labeled questions in the repository load`() {
        val file = Path.of("evals/search-questions.json").readText()

        assertDoesNotThrow { Json.decodeFromString<List<LabeledQuestion>>(file) }
    }
}
