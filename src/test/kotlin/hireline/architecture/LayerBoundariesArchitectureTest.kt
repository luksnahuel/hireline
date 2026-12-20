package hireline.architecture

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import hireline.architecture.HirelineArchitecture.APP_PACKAGES
import hireline.architecture.HirelineArchitecture.DOMAIN_PACKAGES
import hireline.architecture.HirelineArchitecture.GENERATED_JOOQ
import hireline.architecture.HirelineArchitecture.SHARED_KERNEL
import hireline.architecture.HirelineArchitecture.component
import hireline.architecture.HirelineArchitecture.condition
import hireline.architecture.HirelineArchitecture.hireline
import hireline.architecture.HirelineArchitecture.isIn
import hireline.architecture.HirelineArchitecture.violate
import hireline.core.sharedkernel.DomainError
import hireline.platform.bus.Bus
import hireline.platform.time.Clock
import org.junit.jupiter.api.Test

class LayerBoundariesArchitectureTest {
    @Test
    fun `a domain depends only on its own component's domain, the shared kernel, the clock and the language`() {
        classes()
            .that()
            .resideInAPackage(DOMAIN_PACKAGES)
            .should(
                dependOnlyOn(
                    "its own component's domain, the shared kernel, the clock and the language",
                ) { origin, target ->
                    target.isIn("hireline.core.${origin.component}.domain..") ||
                        target.isIn(SHARED_KERNEL) ||
                        target.isEquivalentTo(CLOCK) ||
                        target.isLanguage()
                },
            )
            .check(hireline)
    }

    @Test
    fun `an app layer depends only on its own component's domain and app, platform capability contracts, serialization, logging and the language`() {
        classes()
            .that()
            .resideInAPackage(APP_PACKAGES)
            .should(
                dependOnlyOn(
                    "its own component's domain and app, platform capability contracts, serialization, logging and the language",
                ) { origin, target ->
                    target.isIn("hireline.core.${origin.component}.domain..") ||
                        target.isIn("hireline.core.${origin.component}.app..") ||
                        (target.isIn("hireline.platform.*") && !target.isEquivalentTo(BUS)) ||
                        target.isIn("kotlinx.serialization..") ||
                        target.isIn("org.slf4j..") ||
                        target.isLanguage()
                },
            )
            .check(hireline)
    }

    @Test
    fun `an infrastructure layer reaches another component only through its app contract`() {
        classes()
            .that()
            .resideInAPackage("hireline.core.*.infrastructure..")
            .should(
                dependOnlyOn(
                    "its own component, another component's app, the shared kernel, generated jOOQ, platform and libraries",
                ) { origin, target ->
                    target.isIn("hireline.core.${origin.component}..") ||
                        target.isIn(APP_PACKAGES) ||
                        target.isIn(SHARED_KERNEL) ||
                        target.isIn(GENERATED_JOOQ) ||
                        target.isIn("hireline.platform..") ||
                        !target.isIn("hireline..")
                },
            )
            .check(hireline)
    }

    @Test
    fun `the shared kernel depends only on itself, the clock and libraries`() {
        classes()
            .that()
            .resideInAPackage(SHARED_KERNEL)
            .should(
                dependOnlyOn("itself, the clock and libraries") { _, target ->
                    target.isIn(SHARED_KERNEL) ||
                        target.isEquivalentTo(CLOCK) ||
                        !target.isIn("hireline..")
                },
            )
            .check(hireline)
    }

    @Test
    fun `a driving adapter reaches the core only through the bus, app contracts, shared kernel errors and platform errors`() {
        classes()
            .that()
            .resideInAPackage("hireline.webapi..")
            .should(
                dependOnlyOn(
                    "itself, the bus, platform errors, app contracts, shared kernel errors and libraries",
                ) { _, target ->
                    target.isIn("hireline.webapi..") ||
                        target.isIn("hireline.platform.bus..") ||
                        target.isIn("hireline.platform.errors..") ||
                        target.isIn(APP_PACKAGES) ||
                        (target.isIn(SHARED_KERNEL) &&
                            target.isAssignableTo(DomainError::class.java)) ||
                        !target.isIn("hireline..")
                },
            )
            .check(hireline)
    }

    @Test
    fun `platform depends only on itself and libraries`() {
        classes()
            .that()
            .resideInAPackage("hireline.platform..")
            .should(
                dependOnlyOn("itself and libraries") { _, target ->
                    target.isIn("hireline.platform..") || !target.isIn("hireline..")
                },
            )
            .check(hireline)
    }

    @Test
    fun `startup depends only on itself, platform and libraries`() {
        classes()
            .that()
            .resideInAPackage("hireline.startup..")
            .should(
                dependOnlyOn("itself, platform and libraries") { _, target ->
                    target.isIn("hireline.startup..") ||
                        target.isIn("hireline.platform..") ||
                        !target.isIn("hireline..")
                },
            )
            .check(hireline)
    }

    @Test
    fun `depth-1 platform contracts stay free of concrete providers and transport or DB frameworks`() {
        classes()
            .that()
            .resideInAPackage("hireline.platform.*")
            .should(
                dependOnlyOn("platform contracts and framework-free libraries") { _, target ->
                    !target.isIn("hireline.platform.*.*..") &&
                        FORBIDDEN_PLATFORM_CONTRACT_PACKAGES.none { target.isIn(it) }
                },
            )
            .check(hireline)
    }

    private fun dependOnlyOn(description: String, allowed: (JavaClass, JavaClass) -> Boolean) =
        condition("depend only on $description") { origin, events ->
            origin.directDependenciesFromSelf
                .filterNot { it.targetClass.baseComponentType.isPrimitive }
                .filterNot { allowed(origin, it.targetClass.baseComponentType) }
                .forEach { events.violate(it, it.description) }
        }

    private fun JavaClass.isLanguage(): Boolean = LANGUAGE.any { isIn(it) }

    companion object {
        private val CLOCK = Clock::class.java
        private val BUS = Bus::class.java
        private val LANGUAGE =
            listOf(
                "java.lang..",
                "java.util..",
                "java.time..",
                "kotlin..",
                "org.jetbrains.annotations..",
            )
        private val FORBIDDEN_PLATFORM_CONTRACT_PACKAGES =
            listOf(
                "java.net.http..",
                "io.javalin..",
                "org.jooq..",
                "com.zaxxer.hikari..",
                "org.flywaydb..",
            )
    }
}
