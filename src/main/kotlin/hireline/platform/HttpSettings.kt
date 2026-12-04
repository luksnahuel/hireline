package hireline.platform

data class HttpSettings(val port: Int = DEFAULT_PORT) {
    companion object {
        const val DEFAULT_PORT = 7070
    }
}
