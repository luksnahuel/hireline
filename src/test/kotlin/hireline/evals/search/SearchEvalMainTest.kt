package hireline.evals.search

import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.readText
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class SearchEvalMainTest {
    @Test
    fun `an empty file is reported without database or embeddings settings`() {
        val questions = directory.resolve("search-questions.json").apply { writeText("[]") }

        val output = runWithoutSettings(questions)

        assertEquals("No questions to score.", output.trim())
    }

    private fun runWithoutSettings(questions: Path): String {
        val output = directory.resolve("output.txt")
        val process =
            ProcessBuilder(
                    Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-cp",
                    System.getProperty("java.class.path"),
                    SearchEvalMain::class.java.name,
                    questions.toString(),
                )
                .directory(directory.toFile())
                .redirectErrorStream(true)
                .redirectOutput(output.toFile())
                .apply { environment().clear() }
                .start()
        val ended = process.waitFor(10, TimeUnit.SECONDS)
        if (!ended) process.destroyForcibly().waitFor()
        assertTrue(ended, "The eval did not end: ${output.readText()}")
        assertEquals(0, process.exitValue(), output.readText())
        return output.readText()
    }

    @TempDir private lateinit var directory: Path
}
