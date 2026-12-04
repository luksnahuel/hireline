package hireline.webapi

import io.javalin.Javalin
import javax.sql.DataSource

fun createWebApp(dataSource: DataSource): Javalin = Javalin.create { config ->
    config.routes.get("/health") { ctx -> health(ctx, dataSource) }
}
