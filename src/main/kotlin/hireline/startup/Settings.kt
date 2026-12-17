package hireline.startup

import hireline.platform.embeddings.openai.EmbeddingSettings
import hireline.platform.llm.chatcompletions.LlmSettings

class Settings(
    val database: DatabaseSettings,
    val http: HttpSettings,
    val llm: LlmSettings,
    val embeddings: EmbeddingSettings = defaultEmbeddings(),
    val getOnBoard: GetOnBoardSettings = GetOnBoardSettings(),
) {
    override fun toString() = "Settings($database, $http, $llm, $embeddings, $getOnBoard)"

    companion object {
        const val DEFAULT_EMBEDDING_BASE_URL = "http://localhost:11434/v1"
        const val DEFAULT_EMBEDDING_API_KEY = "ollama"
        const val DEFAULT_EMBEDDING_MODEL = "bge-m3"

        fun fromEnv(): Settings = fromEnv(Env.load())

        fun fromEnv(values: Map<String, String>): Settings = fromEnv(Env(values))

        private fun fromEnv(env: Env): Settings =
            Settings(
                database = DatabaseSettings.fromEnv(env),
                http = HttpSettings.fromEnv(env),
                llm = llmSettingsFromEnv(env),
                embeddings = embeddingSettingsFromEnv(env),
                getOnBoard = GetOnBoardSettings.fromEnv(env),
            )

        private fun llmSettingsFromEnv(env: Env): LlmSettings {
            env.requirePresent("LLM_BASE_URL", "LLM_API_KEY", "LLM_MODEL")
            return LlmSettings(
                baseUrl = env.getValue("LLM_BASE_URL"),
                apiKey = env.getValue("LLM_API_KEY"),
                model = env.getValue("LLM_MODEL"),
                connectTimeout =
                    env.secondsOr(
                        "LLM_CONNECT_TIMEOUT_SECONDS",
                        LlmSettings.DEFAULT_CONNECT_TIMEOUT,
                    ),
                firstByteTimeout =
                    env.secondsOr(
                        "LLM_FIRST_BYTE_TIMEOUT_SECONDS",
                        LlmSettings.DEFAULT_FIRST_BYTE_TIMEOUT,
                    ),
            )
        }

        private fun embeddingSettingsFromEnv(env: Env): EmbeddingSettings =
            EmbeddingSettings(
                baseUrl = env.stringOr("EMBEDDING_BASE_URL", DEFAULT_EMBEDDING_BASE_URL),
                apiKey = env.stringOr("EMBEDDING_API_KEY", DEFAULT_EMBEDDING_API_KEY),
                model = env.stringOr("EMBEDDING_MODEL", DEFAULT_EMBEDDING_MODEL),
                expectedDimensions =
                    env.intOr(
                        "EMBEDDING_DIMENSIONS",
                        EmbeddingSettings.DEFAULT_EXPECTED_DIMENSIONS,
                    ),
                batchSize = env.intOr("EMBEDDING_BATCH_SIZE", EmbeddingSettings.DEFAULT_BATCH_SIZE),
                connectTimeout =
                    env.secondsOr(
                        "EMBEDDING_CONNECT_TIMEOUT_SECONDS",
                        EmbeddingSettings.DEFAULT_CONNECT_TIMEOUT,
                    ),
                requestTimeout =
                    env.secondsOr(
                        "EMBEDDING_REQUEST_TIMEOUT_SECONDS",
                        EmbeddingSettings.DEFAULT_REQUEST_TIMEOUT,
                    ),
            )

        private fun defaultEmbeddings() =
            EmbeddingSettings(
                baseUrl = DEFAULT_EMBEDDING_BASE_URL,
                apiKey = DEFAULT_EMBEDDING_API_KEY,
                model = DEFAULT_EMBEDDING_MODEL,
            )
    }
}
