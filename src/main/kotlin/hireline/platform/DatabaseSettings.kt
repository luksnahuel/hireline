package hireline.platform

class DatabaseSettings(
    val url: String,
    val user: String,
    val password: String,
    val poolSize: Int = DEFAULT_POOL_SIZE,
) {
    override fun toString() = "DatabaseSettings(url=$url, user=$user, poolSize=$poolSize)"

    companion object {
        const val DEFAULT_POOL_SIZE = 10

        fun fromEnv(env: Map<String, String>): DatabaseSettings {
            env.requirePresent("DB_URL", "DB_USER", "DB_PASSWORD")
            return DatabaseSettings(
                url = env.getValue("DB_URL"),
                user = env.getValue("DB_USER"),
                password = env.getValue("DB_PASSWORD"),
                poolSize = env.intOr("DB_POOL_SIZE", DEFAULT_POOL_SIZE),
            )
        }
    }
}
