package hireline

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.PackageMatcher
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import hireline.core.sharedkernel.DomainError
import hireline.platform.bus.Bus
import hireline.platform.time.Clock
import org.junit.jupiter.api.Test

class ArchitectureTest {
    @Test
    fun `a domain depends only on its own component's domain, the shared kernel, the clock and the language`() {
        classes()
            .that()
            .resideInAPackage("hireline.core.*.domain..")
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
    fun `an app layer depends only on its own component's domain and app, platform capability contracts, serialization and the language`() {
        classes()
            .that()
            .resideInAPackage("hireline.core.*.app..")
            .should(
                dependOnlyOn(
                    "its own component's domain and app, platform capability contracts, serialization and the language",
                ) { origin, target ->
                    target.isIn("hireline.core.${origin.component}.domain..") ||
                        target.isIn("hireline.core.${origin.component}.app..") ||
                        (target.isIn("hireline.platform.*") && !target.isEquivalentTo(BUS)) ||
                        target.isIn("kotlinx.serialization..") ||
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
                        target.isIn("hireline.core.*.app..") ||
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
                    "itself, the bus, app contracts, shared kernel errors, depth-1 platform errors and libraries",
                ) { _, target ->
                    target.isIn("hireline.webapi..") ||
                        target.isIn("hireline.platform.bus..") ||
                        target.isIn("hireline.core.*.app..") ||
                        (target.isIn(SHARED_KERNEL) &&
                            target.isAssignableTo(DomainError::class.java)) ||
                        (target.isIn("hireline.platform.*") &&
                            target.isAssignableTo(Throwable::class.java)) ||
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

    companion object {
        private const val SHARED_KERNEL = "hireline.core.sharedkernel.."
        private const val GENERATED_JOOQ = "hireline.infrastructure.jooq.generated.."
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

        private val hireline =
            ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("hireline")

        private val JavaClass.component
            get() = packageName.split('.')[2]

        private fun JavaClass.isIn(packagePattern: String) =
            PackageMatcher.of(packagePattern).matches(packageName)

        private fun JavaClass.isLanguage() = LANGUAGE.any { isIn(it) }

        private fun dependOnlyOn(description: String, allowed: (JavaClass, JavaClass) -> Boolean) =
            object : ArchCondition<JavaClass>("depend only on $description") {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    origin.directDependenciesFromSelf
                        .filterNot { it.targetClass.baseComponentType.isPrimitive }
                        .filterNot { allowed(origin, it.targetClass.baseComponentType) }
                        .forEach { events.add(SimpleConditionEvent.violated(it, it.description)) }
                }
            }
    }
}
