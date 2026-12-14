package hireline.testsupport

import org.jooq.DSLContext
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.extension.RegisterExtension

@Tag("slow")
abstract class DbTest {
    @JvmField @RegisterExtension protected val db = DbTestExtension()

    protected val dsl: DSLContext
        get() = db.dsl

    protected val repositories: JooqChatRepositories
        get() = db.repositories

    protected val scenario: ScenarioBuilder
        get() = db.scenario
}
