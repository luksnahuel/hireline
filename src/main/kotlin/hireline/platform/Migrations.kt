package hireline.platform

import javax.sql.DataSource
import org.flywaydb.core.Flyway

fun runMigrations(dataSource: DataSource) {
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate()
}
