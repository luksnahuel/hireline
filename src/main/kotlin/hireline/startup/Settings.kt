package hireline.startup

import hireline.platform.llm.chatcompletions.LlmSettings

class Settings(val database: DatabaseSettings, val http: HttpSettings, val llm: LlmSettings) {
    override fun toString() = "Settings($database, $http, $llm)"

    companion object {
        fun fromEnv(): Settings = fromEnv(Env.load())

        fun fromEnv(values: Map<String, String>): Settings = fromEnv(Env(values))

        internal fun fromEnv(env: Env): Settings =
            Settings(
                DatabaseSettings.fromEnv(env),
                HttpSettings.fromEnv(env),
                llmSettingsFromEnv(env),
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
    }
}
