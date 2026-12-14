package hireline.startup

import java.time.Duration

data class HttpSettings(
    val port: Int = DEFAULT_PORT,
    val heartbeatInterval: Duration = DEFAULT_HEARTBEAT_INTERVAL,
) {
    companion object {
        const val DEFAULT_PORT = 7070
        val DEFAULT_HEARTBEAT_INTERVAL: Duration = Duration.ofSeconds(15)

        internal fun fromEnv(env: Env): HttpSettings =
            HttpSettings(
                port = env.intOr("HTTP_PORT", DEFAULT_PORT),
                heartbeatInterval =
                    env.secondsOr("HTTP_SSE_HEARTBEAT_SECONDS", DEFAULT_HEARTBEAT_INTERVAL),
            )
    }
}
