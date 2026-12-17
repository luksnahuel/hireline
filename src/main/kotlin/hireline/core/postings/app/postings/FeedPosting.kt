package hireline.core.postings.app.postings

import hireline.core.postings.domain.postings.PostingSection
import java.time.Instant

data class FeedPosting(
    val source: String,
    val externalId: String,
    val title: String,
    val company: String,
    val publicUrl: String,
    val sections: List<PostingSection>,
    val remote: Boolean,
    val remoteModality: String? = null,
    val countries: List<String> = emptyList(),
    val lang: String? = null,
    val seniority: String? = null,
    val modality: String? = null,
    val tags: List<String> = emptyList(),
    val minSalary: Int? = null,
    val maxSalary: Int? = null,
    val publishedAt: Instant? = null,
    val contentHash: String,
) {
    fun renderedDescription(): String =
        sections
            .mapNotNull { section ->
                val body = section.body.trim()
                if (body.isEmpty()) return@mapNotNull null
                val heading = section.heading?.trim()?.takeIf { it.isNotEmpty() }
                if (heading != null) "$heading\n$body" else body
            }
            .joinToString("\n\n")

    override fun toString() =
        "FeedPosting(source=$source, externalId=$externalId, title=$title, " +
            "company=$company, contentHash=$contentHash)"
}
