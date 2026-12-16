package hireline.core.postings.domain.postings

import java.time.Instant

class PostingDetails(
    val title: String,
    val company: String,
    val publicUrl: String,
    val description: String,
    val remote: Boolean,
    val remoteModality: String? = null,
    countries: List<String> = emptyList(),
    val lang: String? = null,
    val seniority: String? = null,
    val modality: String? = null,
    tags: List<String> = emptyList(),
    val minSalary: Int? = null,
    val maxSalary: Int? = null,
    val publishedAt: Instant? = null,
    val contentHash: String,
) {
    val countries: List<String> = countries.toList()
    val tags: List<String> = tags.toList()

    init {
        requireNonBlank(title, "title")
        requireNonBlank(company, "company")
        requireNonBlank(publicUrl, "publicUrl")
        requireNonBlank(description, "description")
        requireNonBlank(contentHash, "contentHash")
    }

    override fun equals(other: Any?) =
        other is PostingDetails &&
            title == other.title &&
            company == other.company &&
            publicUrl == other.publicUrl &&
            description == other.description &&
            remote == other.remote &&
            remoteModality == other.remoteModality &&
            countries == other.countries &&
            lang == other.lang &&
            seniority == other.seniority &&
            modality == other.modality &&
            tags == other.tags &&
            minSalary == other.minSalary &&
            maxSalary == other.maxSalary &&
            publishedAt == other.publishedAt &&
            contentHash == other.contentHash

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + company.hashCode()
        result = 31 * result + publicUrl.hashCode()
        result = 31 * result + description.hashCode()
        result = 31 * result + remote.hashCode()
        result = 31 * result + (remoteModality?.hashCode() ?: 0)
        result = 31 * result + countries.hashCode()
        result = 31 * result + (lang?.hashCode() ?: 0)
        result = 31 * result + (seniority?.hashCode() ?: 0)
        result = 31 * result + (modality?.hashCode() ?: 0)
        result = 31 * result + tags.hashCode()
        result = 31 * result + (minSalary ?: 0)
        result = 31 * result + (maxSalary ?: 0)
        result = 31 * result + (publishedAt?.hashCode() ?: 0)
        result = 31 * result + contentHash.hashCode()
        return result
    }

    override fun toString() =
        "PostingDetails(title=$title, company=$company, contentHash=$contentHash)"

    private fun requireNonBlank(value: String, field: String) {
        if (value.isBlank()) {
            throw InvalidPostingError("Posting $field must not be blank")
        }
    }
}
