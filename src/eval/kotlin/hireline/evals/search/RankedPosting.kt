package hireline.evals.search

data class RankedPosting(
    val externalId: String,
    val title: String,
    val rank: Int,
    val distance: Double,
)
