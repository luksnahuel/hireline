package hireline.core.postings.infrastructure.sources

import hireline.core.postings.domain.postings.PostingSection
import java.security.MessageDigest

class PostingContentHash {
    fun compute(title: String, company: String, sections: List<PostingSection>): String {
        val digest = MessageDigest.getInstance(ALGORITHM)
        updateField(digest, title.trim())
        updateField(digest, company.trim())
        for (section in sections) {
            updateField(digest, section.heading?.trim().orEmpty())
            updateField(digest, section.body.trim())
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun updateField(digest: MessageDigest, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        digest.update(bytes.size.toString().toByteArray(Charsets.UTF_8))
        digest.update(LENGTH_DELIMITER)
        digest.update(bytes)
        digest.update(FIELD_DELIMITER)
    }

    companion object {
        private const val ALGORITHM = "SHA-256"
        private const val LENGTH_DELIMITER: Byte = ':'.code.toByte()
        private const val FIELD_DELIMITER: Byte = '\n'.code.toByte()
    }
}
