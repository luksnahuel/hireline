package hireline.platform

data class HttpSettings(val port: Int = DEFAULT_PORT) {
    companion object {
        const val DEFAULT_PORT = 7070

        fun fromEnv(env: Map<String, String>): HttpSettings =
            HttpSettings(port = env.intOr("HTTP_PORT", DEFAULT_PORT))
    }
}
