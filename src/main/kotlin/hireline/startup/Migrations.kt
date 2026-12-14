package hireline.startup

import javax.sql.DataSource
import org.flywaydb.core.Flyway

class Migrations(private val dataSource: DataSource) {
    fun run() {
        Flyway.configure().dataSource(dataSource).locations(MIGRATIONS_LOCATION).load().migrate()
    }

    companion object {
        private const val MIGRATIONS_LOCATION = "classpath:db/migration"
    }
}
