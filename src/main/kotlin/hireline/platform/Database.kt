package hireline.platform

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import javax.sql.DataSource
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL

fun createDataSource(settings: DatabaseSettings): HikariDataSource =
    HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = settings.url
            username = settings.user
            password = settings.password
            maximumPoolSize = settings.poolSize
            initializationFailTimeout = -1
            connectionTimeout = 3_000
            // Shorter than connectionTimeout, so a timeout carries the SQLState the retry reads.
            addDataSourceProperty("connectTimeout", 2)
        },
    )

fun waitForDatabase(dataSource: DataSource) {
    retryDatabaseConnection { dataSource.connection.use {} }
}

fun createDslContext(dataSource: DataSource): DSLContext =
    DSL.using(dataSource, SQLDialect.POSTGRES)
