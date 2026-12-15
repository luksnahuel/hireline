package hireline.testsupport.core.postings.postings

import hireline.core.postings.domain.postings.EmbeddingVector
import hireline.testsupport.fixtures.TestExamples
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger

object PostingExamples {
    const val SOURCE_GETONBOARD = "getonboard"
    const val SOURCE_LINKEDIN = "linkedin"
    const val EXTERNAL_ID_KOTLIN = "kotlin-sr-123"
    const val EXTERNAL_ID_PLATFORM = "platform-staff-456"
    const val TITLE_KOTLIN = "Senior Kotlin Engineer"
    const val TITLE_PLATFORM = "Staff Platform Engineer"
    const val TITLE_UPDATED = "Principal Kotlin Backend Engineer"
    const val COMPANY_ACME = "Acme Payments"
    const val COMPANY_HORIZON = "Horizon Cloud"
    const val URL_KOTLIN = "https://www.getonbrd.com/jobs/programming/kotlin-sr-123"
    const val URL_PLATFORM = "https://www.getonbrd.com/jobs/devops/platform-staff-456"
    const val DESCRIPTION_KOTLIN =
        "Build resilient Kotlin and PostgreSQL payment pipelines for Latin America."
    const val DESCRIPTION_UPDATED =
        "Lead high-throughput Kotlin billing services, Postgres tuning, and event-driven settlement."
    const val DESCRIPTION_PLATFORM =
        "Own Kubernetes, Terraform, and observability across multi-region clusters."
    const val HASH_V1 = "sha256:9f86d081884c7d659a2feaa0c55ad015"
    const val HASH_V2 = "sha256:4b227777d4dd1fc61c6f884f48641d02"
    const val EMBEDDING_MODEL = "text-embedding-3-small"
    const val CHUNK_ABOUT =
        "Senior Kotlin Engineer — Acme Payments | About\n\nBuild resilient Kotlin and PostgreSQL payment pipelines."
    const val CHUNK_REQUIREMENTS =
        "Senior Kotlin Engineer — Acme Payments | Requirements\n\n5+ years designing distributed JVM backends."
    const val CHUNK_BENEFITS =
        "Senior Kotlin Engineer — Acme Payments | Benefits\n\nFully remote team with annual learning budget."

    val INGESTED_AT: Instant = Instant.parse("2026-12-15T13:00:00Z")
    val UPDATED_AT: Instant = Instant.parse("2026-12-15T14:00:00Z")
    val PUBLISHED_AT: Instant = Instant.parse("2026-12-14T18:30:00Z")

    private val externalIdSequence = AtomicInteger(1000)

    val titles =
        TestExamples(
            TITLE_KOTLIN,
            TITLE_PLATFORM,
            "Senior Data Engineer",
        )

    val companies =
        TestExamples(
            COMPANY_ACME,
            COMPANY_HORIZON,
            "Andes Fintech",
        )

    val descriptions =
        TestExamples(
            DESCRIPTION_KOTLIN,
            DESCRIPTION_PLATFORM,
            "Design real-time analytics pipelines using Kafka and PostgreSQL.",
        )

    val chunkContents =
        TestExamples(
            CHUNK_ABOUT,
            CHUNK_REQUIREMENTS,
            CHUNK_BENEFITS,
        )

    fun nextExternalId(): String = "posting-${externalIdSequence.getAndIncrement()}"

    fun vector1024(seed: Int = 1): EmbeddingVector =
        EmbeddingVector(
            FloatArray(1024) { index ->
                when (index) {
                    0 -> -0.0123f * seed
                    1 -> 1.0e-7f * seed
                    2 -> 0.9999f / seed
                    else -> (((index + seed) % 23) - 11) * 0.0125f
                }
            },
        )
}
