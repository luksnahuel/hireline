package hireline.platform.upstream

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class ProviderQuota {
    fun isExhaustedIn(errorBody: String): Boolean {
        val detail = parseErrorDetail(errorBody) ?: return false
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
        private const val SPEND_LIMIT_SUFFIX = "_spend_limit_exceeded"
        private val BILLING_DENYLIST = setOf("insufficient_quota", "credit_balance_exhausted")
        private val json = Json { ignoreUnknownKeys = true }
    }
}
