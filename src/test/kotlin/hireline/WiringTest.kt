package hireline

import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import hireline.platform.bus.Command
import hireline.platform.bus.Query
import hireline.testsupport.core.postings.postings.FakePostingFeed
import hireline.testsupport.fixtures.MemoryRepositoryProvider
import hireline.testsupport.platform.embeddings.FakeEmbeddings
import hireline.testsupport.platform.llm.FakeChatClient
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WiringTest {
    @Test
    fun `HirelineApp registers a bus handler for every concrete Command and Query`() {
        val discovered =
            ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("hireline.core")
                .filter { clazz ->
                    clazz.packageName.contains(".app.") || clazz.packageName.endsWith(".app")
                }
                .filter { clazz ->
                    !clazz.isInterface && !clazz.modifiers.contains(JavaModifier.ABSTRACT)
                }
                .filter { clazz ->
                    clazz.isAssignableTo(Command::class.java) ||
                        clazz.isAssignableTo(Query::class.java)
                }
        assertTrue(discovered.isNotEmpty(), "Expected at least one Command or Query to be wired")

        val repositories = MemoryRepositoryProvider()
        val bus =
            HirelineApp.wireBus(
                conversations = repositories.conversations,
                messages = repositories.messages,
                chatClient = FakeChatClient(),
                postings = repositories.postings,
                postingFeed = FakePostingFeed(),
                embeddings = FakeEmbeddings(),
                database = DSL.using(SQLDialect.POSTGRES),
            )

        val missing = discovered.filterNot { bus.hasHandlerFor(it.reflect().kotlin) }
        assertEquals(
            emptyList<String>(),
            missing.map { it.fullName },
            "Every Command and Query must be registered in HirelineApp.wireBus",
        )
    }
}
