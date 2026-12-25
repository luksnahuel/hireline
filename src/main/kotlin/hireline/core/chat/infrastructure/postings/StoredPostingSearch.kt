package hireline.core.chat.infrastructure.postings

import hireline.core.chat.app.messages.FoundPosting
import hireline.core.chat.app.messages.PostingSearch
import hireline.core.postings.app.postings.SearchPostings
import hireline.core.postings.app.postings.models.PostingMatchDto
import hireline.platform.bus.Bus

class StoredPostingSearch(private val bus: Bus) : PostingSearch {
    override fun closestTo(question: String): List<FoundPosting> =
        bus.ask(SearchPostings(question)).map(::foundPostingOf)

    private fun foundPostingOf(match: PostingMatchDto) =
        FoundPosting(
            title = match.title,
            company = match.company,
            url = match.publicUrl,
            remote = match.remote,
            countries = match.countries,
            seniority = match.seniority,
            excerpt = match.excerpt,
        )
}
