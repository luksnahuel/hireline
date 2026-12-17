package hireline.core.postings.app.postings

import hireline.core.postings.app.postings.models.PostingDetailDto
import hireline.platform.bus.Query

data class GetPosting(val postingId: String) : Query<PostingDetailDto>
