package hireline.evals.search.scoring

data class RankedPosting(
    val externalId: String,
    val title: String,
    val rank: Int,
    val distance: Double,
)
