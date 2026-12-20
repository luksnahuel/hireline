package hireline.architecture

import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import hireline.architecture.HirelineArchitecture.GENERATED_JOOQ
import hireline.architecture.HirelineArchitecture.condition
import hireline.architecture.HirelineArchitecture.hirelineTests
import hireline.architecture.HirelineArchitecture.isIn
import hireline.architecture.HirelineArchitecture.predicate
import hireline.architecture.HirelineArchitecture.violate
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Tags
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest

class TestSuiteArchitectureTest {
    @Test
    fun `tests never redirect System out or System err`() {
        assertTrue(hirelineTests.isNotEmpty(), "Expected test classes to be imported")
        classes()
            .that()
            .resideInAPackage("hireline..")
            .should(notRedirectStandardStreams())
            .check(hirelineTests)
    }

    @Test
    fun `tests using Postgres or API runtime carry the slow tag`() {
        assertTrue(hirelineTests.isNotEmpty(), "Expected test classes to be imported")
        classes()
            .that()
            .resideInAPackage("hireline..")
            .and(notInTestSupport)
            .and(isExecutableTestClass)
            .should(tagSlowWhenUsingPostgresOrApiRuntime())
            .check(hirelineTests)
    }

    @Test
    fun `platform tests stay isolated from core components and generated jOOQ`() {
        assertTrue(hirelineTests.isNotEmpty(), "Expected test classes to be imported")
        noClasses()
            .that()
            .resideInAPackage("hireline.platform..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("hireline.core..", GENERATED_JOOQ)
            .check(hirelineTests)
    }

    @Test
    fun `Memory repositories never depend on jOOQ or generated tables`() {
        assertTrue(hirelineTests.isNotEmpty(), "Expected test classes to be imported")
        noClasses()
            .that()
            .resideInAPackage("hireline.testsupport..")
            .and()
            .haveSimpleNameStartingWith("Memory")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.jooq..", GENERATED_JOOQ)
            .check(hirelineTests)
    }

    private fun notRedirectStandardStreams() =
        condition("not call System.setOut or System.setErr") { origin, events ->
            origin.methodCallsFromSelf
                .filter { call ->
                    call.targetOwner.isEquivalentTo(System::class.java) &&
                        (call.name == "setOut" || call.name == "setErr")
                }
                .forEach { call -> events.violate(call, call.description) }
        }

    private fun tagSlowWhenUsingPostgresOrApiRuntime() =
        condition("carry @Tag(\"slow\") when referencing TestPostgres, DbTest, or ApiTest") {
            origin,
            events ->
            val usesSlowInfra =
                origin.directDependenciesFromSelf.any {
                    it.targetClass.baseComponentType.fullName in SLOW_TEST_INFRA_CLASSES
                } || origin.allRawSuperclasses.any { it.fullName in SLOW_TEST_INFRA_CLASSES }
            if (!usesSlowInfra) return@condition

            val hasSlowTag =
                (listOf(origin) + origin.allRawSuperclasses).any { clazz ->
                    val directTag =
                        clazz.isAnnotatedWith(Tag::class.java) &&
                            clazz.getAnnotationOfType(Tag::class.java).value == "slow"
                    val multiTags =
                        clazz.isAnnotatedWith(Tags::class.java) &&
                            clazz.getAnnotationOfType(Tags::class.java).value.any {
                                it.value == "slow"
                            }
                    directTag || multiTags
                }
            if (!hasSlowTag) {
                events.violate(
                    origin,
                    "${origin.fullName} uses Postgres/API test infrastructure and must carry @Tag(\"slow\")",
                )
            }
        }

    companion object {
        private val SLOW_TEST_INFRA_CLASSES =
            setOf(
                "hireline.testsupport.testing.TestPostgres",
                "hireline.testsupport.testing.DbTestExtension",
                "hireline.testsupport.testing.DbTest",
                "hireline.testsupport.testing.ApiTest",
            )
        private val notInTestSupport =
            predicate("not in hireline.testsupport") { !it.isIn("hireline.testsupport..") }
        private val isExecutableTestClass =
            predicate("a concrete JUnit test class") { input ->
                !input.isInterface &&
                    !input.modifiers.contains(JavaModifier.ABSTRACT) &&
                    !input.isAnonymousClass &&
                    !input.isLocalClass &&
                    input.allMethods.any {
                        it.isAnnotatedWith(Test::class.java) ||
                            it.isAnnotatedWith(ParameterizedTest::class.java)
                    }
            }
    }
}
