package hireline.startup

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL

class Database(
    settings: DatabaseSettings,
    private val retry: DatabaseRetry = DatabaseRetry(),
) : AutoCloseable {
    val dataSource: HikariDataSource = createDataSource(settings)
    val dsl: DSLContext = DSL.using(dataSource, SQLDialect.POSTGRES)

    fun waitUntilReady() {
        retry.run { dataSource.connection.use {} }
    }

    override fun close() {
        dataSource.close()
    }

    private fun createDataSource(settings: DatabaseSettings): HikariDataSource =
        HikariDataSource(
            HikariConfig().apply {
                jdbcUrl = settings.url
                username = settings.user
                password = settings.password
                maximumPoolSize = settings.poolSize
                initializationFailTimeout = -1
                connectionTimeout = 3_000
                // Shorter than connectionTimeout, so a timeout carries the SQLState the retry
                // reads.
                addDataSourceProperty("connectTimeout", 2)
            },
        )
}
