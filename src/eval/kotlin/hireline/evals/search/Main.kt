package hireline.evals.search

import hireline.core.postings.infrastructure.queries.GetPostingsHandler
import hireline.core.postings.infrastructure.queries.SearchPostingsHandler
import hireline.evals.search.questions.LabeledQuestion
import hireline.evals.search.questions.StaleLabelsError
import hireline.evals.search.report.SearchReport
import hireline.evals.search.scoring.SearchEval
import hireline.evals.search.scoring.SearchScore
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

object Main {
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val questions = readLabeledQuestions(Path.of(args.single()))
            val score = scoreProductionSearch(questions)
            println(SearchReport(score).text())
        } catch (e: StaleLabelsError) {
            System.err.println(e.message)
            exitProcess(1)
        }
    }

    private fun readLabeledQuestions(file: Path) =
        Json.decodeFromString<List<LabeledQuestion>>(file.readText())

    private fun scoreProductionSearch(questions: List<LabeledQuestion>): SearchScore {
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
