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
    }
}
