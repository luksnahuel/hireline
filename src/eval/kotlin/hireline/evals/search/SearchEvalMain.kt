package hireline.evals.search

import hireline.core.postings.infrastructure.queries.GetPostingsHandler
import hireline.core.postings.infrastructure.queries.SearchPostingsHandler
import hireline.platform.embeddings.Embeddings
import hireline.platform.embeddings.openai.OpenAiEmbeddingsClient
import hireline.startup.Database
import hireline.startup.DatabaseSettings
import hireline.startup.Env
import hireline.startup.Settings
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.system.exitProcess
import kotlinx.serialization.json.Json
import org.jooq.DSLContext

object SearchEvalMain {
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            println(report(Path.of(args.single())))
        } catch (e: StaleLabelsError) {
            System.err.println(e.message)
            exitProcess(1)
        }
    }

    private fun report(questionsFile: Path): String {
        val questions = Json.decodeFromString<List<LabeledQuestion>>(questionsFile.readText())
        return SearchReport(score(questions)).text()
    }

    private fun score(questions: List<LabeledQuestion>): SearchScore {
        if (questions.isEmpty()) {
            return SearchScore(emptyList(), SearchPostingsHandler.DEFAULT_MAX_POSTINGS)
        }
        val env = Env.load()
        return Database(DatabaseSettings.fromEnv(env)).use { database ->
            OpenAiEmbeddingsClient(Settings.embeddingSettingsFromEnv(env)).use { embeddings ->
                searchEval(database.dsl, embeddings).run(questions)
            }
        }
    }

    private fun searchEval(database: DSLContext, embeddings: Embeddings) =
        SearchEval(
            storedPostings = GetPostingsHandler(database),
            search = SearchPostingsHandler(database, embeddings),
            searchWithoutLimits =
                SearchPostingsHandler(
                    database,
                    embeddings,
                    maxPostings = Int.MAX_VALUE,
                    maxDistance = LARGEST_COSINE_DISTANCE,
                ),
            maxPostings = SearchPostingsHandler.DEFAULT_MAX_POSTINGS,
        )

    private const val LARGEST_COSINE_DISTANCE = 2.0
}
