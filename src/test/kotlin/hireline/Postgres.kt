package hireline

import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

fun pgvectorContainer(): PostgreSQLContainer =
    PostgreSQLContainer(
        DockerImageName.parse(System.getProperty("pgvectorImage"))
            .asCompatibleSubstituteFor("postgres"),
    )
