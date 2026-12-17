package hireline.core.postings.app.postings

import hireline.core.postings.app.postings.models.PostingSummaryDto
import hireline.platform.bus.Query

data object GetPostings : Query<List<PostingSummaryDto>>
