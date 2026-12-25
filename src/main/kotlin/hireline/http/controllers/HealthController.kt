package hireline.http.controllers

import io.javalin.config.RoutesConfig
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import java.sql.SQLException
import javax.sql.DataSource
import org.slf4j.LoggerFactory

class HealthController(private val dataSource: DataSource) {
    fun registerRoutes(routes: RoutesConfig) {
        routes.get("/health", ::health)
    }

    private fun health(ctx: Context) {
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

    private val log = LoggerFactory.getLogger(HealthController::class.java)

    companion object {
        private const val QUERY_TIMEOUT_SECONDS = 3
    }
}
