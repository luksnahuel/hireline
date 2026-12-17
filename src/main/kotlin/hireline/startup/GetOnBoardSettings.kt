package hireline.startup

import java.time.Duration

class GetOnBoardSettings(
    baseUrl: String? = null,
    val perPage: Int? = null,
    val connectTimeout: Duration? = null,
    val requestTimeout: Duration? = null,
    val retryDelays: List<Duration>? = null,
) {
    val baseUrl: String? = baseUrl?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }

    override fun toString() =
        "GetOnBoardSettings(baseUrl=${baseUrl ?: "<default>"}, perPage=$perPage, " +
            "connectTimeout=$connectTimeout, requestTimeout=$requestTimeout, " +
            "retryDelays=$retryDelays)"

    companion object {
        internal fun fromEnv(env: Env): GetOnBoardSettings =
            GetOnBoardSettings(baseUrl = env.stringOrNull("GETONBOARD_BASE_URL"))
    }
}
