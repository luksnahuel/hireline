package hireline.platform

class LlmSettings(val baseUrl: String, val apiKey: String, val model: String) {
    override fun toString() = "LlmSettings(baseUrl=$baseUrl, model=$model)"
}
