package hireline.webapi.models

import hireline.core.postings.app.postings.IngestPostings
import kotlinx.serialization.Serializable

@Serializable
class IngestPostingsRequest(
    val category: String = IngestPostings.DEFAULT_CATEGORY,
    val maxPages: Int = IngestPostings.DEFAULT_MAX_PAGES,
)
