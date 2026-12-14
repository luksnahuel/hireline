package hireline.testsupport.testing

import hireline.startup.Migrations
import java.sql.Connection
import java.sql.DriverManager
import javax.sql.DataSource
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.postgresql.ds.PGSimpleDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

object TestPostgres {
    private val container: PostgreSQLContainer by lazy {
        createContainer().also { postgres ->
            postgres.start()
            Migrations(dataSourceFor(postgres)).run()
            Runtime.getRuntime().addShutdownHook(Thread { postgres.stop() })
        }
    }

    val jdbcUrl: String
        get() = container.jdbcUrl

    val username: String
        get() = container.username

    val password: String
        get() = container.password

    fun dataSource(): DataSource = dataSourceFor(container)

    fun openConnection(): Connection = DriverManager.getConnection(jdbcUrl, username, password)

    fun truncateAllTables(dsl: DSLContext) {
        val tables =
            dsl.fetch(
                    """
                    SELECT tablename
                    FROM pg_tables
                    WHERE schemaname = 'public'
                      AND tablename <> 'flyway_schema_history'
                    """,
                )
                .getValues(0, String::class.java)
        if (tables.isNotEmpty()) {
            val tableList = tables.joinToString(", ") { "\"$it\"" }
            dsl.execute("TRUNCATE TABLE $tableList RESTART IDENTITY CASCADE")
        }
    }

    fun dsl(): DSLContext = DSL.using(dataSource(), SQLDialect.POSTGRES)

    fun createContainer(): PostgreSQLContainer =
        PostgreSQLContainer(
            DockerImageName.parse(System.getProperty("pgvectorImage"))
                .asCompatibleSubstituteFor("postgres"),
        )

    private fun dataSourceFor(postgres: PostgreSQLContainer): DataSource =
        PGSimpleDataSource().apply {
            setUrl(postgres.jdbcUrl)
            user = postgres.username
            password = postgres.password
        }
}
