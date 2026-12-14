package hireline.testsupport.testing

import hireline.platform.time.Clock
import hireline.testsupport.core.chat.conversations.ConversationExamples
import hireline.testsupport.fixtures.JooqRepositoryProvider
import hireline.testsupport.fixtures.RepositoryProvider
import hireline.testsupport.fixtures.ScenarioBuilder
import java.sql.Connection
import java.sql.Savepoint
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.Transaction
import org.jooq.TransactionContext
import org.jooq.TransactionProvider
import org.jooq.impl.DSL
import org.jooq.impl.DefaultConfiguration
import org.junit.jupiter.api.extension.AfterEachCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext

class DbTestExtension : BeforeEachCallback, AfterEachCallback {
    private lateinit var connection: Connection
    lateinit var dsl: DSLContext
        private set

    lateinit var repositories: RepositoryProvider
        private set

    lateinit var scenario: ScenarioBuilder
        private set

    override fun beforeEach(context: ExtensionContext) {
        Clock.stoppedAt(DEFAULT_NOW)
        connection = TestPostgres.openConnection().apply { autoCommit = false }
        val configuration =
            DefaultConfiguration()
                .set(connection)
                .set(SQLDialect.POSTGRES)
                .set(SavepointTransactionProvider(connection))
        dsl = DSL.using(configuration)
        repositories = JooqRepositoryProvider(dsl)
        scenario = ScenarioBuilder(repositories)
    }

    override fun afterEach(context: ExtensionContext) {
        Clock.live()
        if (::connection.isInitialized) {
            try {
                connection.rollback()
            } finally {
                connection.close()
            }
        }
    }

    private class SavepointTransactionProvider(private val connection: Connection) :
        TransactionProvider {
        override fun begin(ctx: TransactionContext) {
            ctx.transaction(SavepointTransaction(connection.setSavepoint()))
        }

        override fun commit(ctx: TransactionContext) {
            val tx = ctx.transaction() as SavepointTransaction
            connection.releaseSavepoint(tx.savepoint)
        }

        override fun rollback(ctx: TransactionContext) {
            val tx = ctx.transaction() as SavepointTransaction
            connection.rollback(tx.savepoint)
        }

        private class SavepointTransaction(val savepoint: Savepoint) : Transaction
    }

    companion object {
        val DEFAULT_NOW: Instant = ConversationExamples.DEFAULT_CREATED_AT
    }
}
