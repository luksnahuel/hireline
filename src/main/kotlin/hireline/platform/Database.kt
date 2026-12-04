package hireline.platform

import javax.sql.DataSource
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.postgresql.ds.PGSimpleDataSource

fun createDataSource(config: Config): DataSource =
    PGSimpleDataSource().apply {
        setURL(config.dbUrl)
        user = config.dbUser
        password = config.dbPassword
        connectTimeout = 3 // seconds
    }

fun waitForDatabase(dataSource: DataSource) {
    retryDatabaseConnection { dataSource.connection.use {} }
}

fun createDslContext(dataSource: DataSource): DSLContext =
    DSL.using(dataSource, SQLDialect.POSTGRES)
