package hireline.platform

import io.github.cdimascio.dotenv.Dotenv

class Config(
    val dbUrl: String,
    val dbUser: String,
    val dbPassword: String,
    val httpPort: Int,
    val llmBaseUrl: String,
    val llmApiKey: String,
    val llmModel: String,
    val dbPoolSize: Int = DEFAULT_DB_POOL_SIZE,
) {
    // Leaves out the password and the API key, so the config can be logged.
    override fun toString() =
        "Config(dbUrl=$dbUrl, dbUser=$dbUser, dbPoolSize=$dbPoolSize, httpPort=$httpPort, llmBaseUrl=$llmBaseUrl, llmModel=$llmModel)"

    companion object {
        const val DEFAULT_DB_POOL_SIZE = 10

        fun fromEnv(env: Map<String, String> = loadEnv()): Config {
            val names =
                listOf(
                    "DB_URL",
                    "DB_USER",
                    "DB_PASSWORD",
                    "HTTP_PORT",
                    "LLM_BASE_URL",
                    "LLM_API_KEY",
                    "LLM_MODEL",
                )
            val missing = names.filter { env[it].isNullOrBlank() }
            require(missing.isEmpty()) {
                "Missing environment variables: ${missing.joinToString()}"
            }

            val port = env.getValue("HTTP_PORT")
            return Config(
                dbUrl = env.getValue("DB_URL"),
                dbUser = env.getValue("DB_USER"),
                dbPassword = env.getValue("DB_PASSWORD"),
                httpPort =
                    requireNotNull(port.toIntOrNull()) { "HTTP_PORT is not a number: $port" },
                llmBaseUrl = env.getValue("LLM_BASE_URL"),
                llmApiKey = env.getValue("LLM_API_KEY"),
                llmModel = env.getValue("LLM_MODEL"),
                dbPoolSize =
                    env["DB_POOL_SIZE"]?.let { size ->
                        requireNotNull(size.toIntOrNull()) { "DB_POOL_SIZE is not a number: $size" }
                    } ?: DEFAULT_DB_POOL_SIZE,
            )
        }
    }
}

private fun loadEnv(): Map<String, String> =
    Dotenv.configure().ignoreIfMissing().load().entries().associate { it.key to it.value }
