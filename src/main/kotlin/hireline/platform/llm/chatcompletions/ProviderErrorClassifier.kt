package hireline.platform.llm.chatcompletions

import hireline.platform.errors.UpstreamError
import hireline.platform.llm.LlmProviderError
import hireline.platform.llm.LlmRateLimitedError
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal class ProviderErrorClassifier {
    fun errorFor(status: Int, body: String): UpstreamError =
        if (status == TOO_MANY_REQUESTS && !isBillingOrQuotaError(body)) {
            LlmRateLimitedError(body)
        } else {
            LlmProviderError(status, body)
        }

    private fun isBillingOrQuotaError(body: String): Boolean {
        val detail = parseErrorDetail(body) ?: return false
        return listOfNotNull(detail.code, detail.type).any(::matchesBillingDenylist)
    }

    private fun parseErrorDetail(body: String): ErrorDetail? =
        try {
            json.decodeFromString<ErrorEnvelope>(body).error
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun matchesBillingDenylist(value: String): Boolean {
        val normalized = value.lowercase()
        return normalized in BILLING_DENYLIST ||
            (normalized.endsWith(SPEND_LIMIT_SUFFIX) &&
                normalized.length > SPEND_LIMIT_SUFFIX.length)
    }

    @Serializable private class ErrorEnvelope(val error: ErrorDetail? = null)

    @Serializable private class ErrorDetail(val code: String? = null, val type: String? = null)

    companion object {
        private const val TOO_MANY_REQUESTS = 429
        private const val SPEND_LIMIT_SUFFIX = "_spend_limit_exceeded"
        private val BILLING_DENYLIST = setOf("insufficient_quota", "credit_balance_exhausted")
        private val json = Json { ignoreUnknownKeys = true }
    }
}
