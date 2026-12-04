package hireline.webapi

import io.javalin.http.Context
import io.javalin.http.HttpStatus
import java.sql.SQLException
import javax.sql.DataSource
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("hireline.webapi.Health")

private const val QUERY_TIMEOUT_SECONDS = 3

fun health(ctx: Context, dataSource: DataSource) {
    try {
        dataSource.connection.use { connection ->
            connection.createStatement().use { statement ->
                statement.queryTimeout = QUERY_TIMEOUT_SECONDS
                statement.execute("SELECT 1")
            }
        }
        ctx.status(HttpStatus.OK).result("ok")
    } catch (e: SQLException) {
        log.warn("Health check failed: {}", e.message)
        ctx.status(HttpStatus.SERVICE_UNAVAILABLE).result("database unavailable")
    }
}
