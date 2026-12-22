package hireline.core.chat.app.messages

data class FoundPosting(
    val title: String,
    val company: String,
    val url: String,
    val remote: Boolean,
    val countries: List<String>,
    val seniority: String?,
    val excerpt: String,
) {
    override fun toString() =
        "FoundPosting(title=$title, company=$company, url=$url, remote=$remote, " +
            "countries=$countries, seniority=$seniority, excerptLength=${excerpt.length})"
}
