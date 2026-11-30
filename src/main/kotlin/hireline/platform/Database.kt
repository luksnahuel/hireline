package hireline.platform

import javax.sql.DataSource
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
