package hireline.architecture

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import hireline.architecture.HirelineArchitecture.DOMAIN_PACKAGES
import hireline.architecture.HirelineArchitecture.checkErrorHierarchy
import hireline.architecture.HirelineArchitecture.condition
import hireline.architecture.HirelineArchitecture.findMethod
import hireline.architecture.HirelineArchitecture.hireline
import hireline.architecture.HirelineArchitecture.isAggregate
import hireline.architecture.HirelineArchitecture.isIn
import hireline.architecture.HirelineArchitecture.notInGeneratedJooq
import hireline.architecture.HirelineArchitecture.predicate
import hireline.architecture.HirelineArchitecture.violate
import hireline.core.sharedkernel.DomainError
import hireline.core.sharedkernel.Id
import org.junit.jupiter.api.Test

class DomainModelingArchitectureTest {
    @Test
    fun `no production file outside Main defines top-level procedural functions or properties`() {
        noClasses()
            .that()
            .resideInAPackage("hireline..")
            .and(notInGeneratedJooq)
            .and(notMainKt)
            .should()
            .haveSimpleNameEndingWith("Kt")
            .check(hireline)
    }

    @Test
    fun `domain classes never construct IllegalArgumentException or IllegalStateException`() {
        classes()
            .that()
            .resideInAPackage(DOMAIN_PACKAGES)
            .should(notConstructGenericRuntimeExceptions())
            .check(hireline)
    }

    @Test
    fun `core classes never read wall-clock time directly`() {
        classes()
            .that()
            .resideInAPackage("hireline.core..")
            .should(notCallWallClockDirectly())
            .check(hireline)
    }

    @Test
    fun `aggregates hide constructors and override equals and hashCode`() {
        classes()
            .that()
            .resideInAPackage(DOMAIN_PACKAGES)
            .and(isAggregate)
            .should(followAggregateInvariants())
            .check(hireline)
    }

    @Test
    fun `core errors extend DomainError and follow the Error naming rule`() {
        checkErrorHierarchy("hireline.core..", DomainError::class.java)
    }

    @Test
    fun `typed Ids extend Id, reside in domain packages, and end with Id`() {
        classes()
            .that()
            .areAssignableTo(Id::class.java)
            .and(notSharedKernelId)
            .should()
            .resideInAPackage(DOMAIN_PACKAGES)
            .andShould()
            .haveSimpleNameEndingWith("Id")
            .check(hireline)
    }

    @Test
    fun `enums in hireline use plural names`() {
        classes()
            .that()
            .resideInAPackage("hireline..")
            .and(notInGeneratedJooq)
            .and(isEnumClass)
            .should()
            .haveSimpleNameEndingWith("s")
            .check(hireline)
    }

    @Test
    fun `core classes are not named after a platform type they depend on`() {
        classes()
            .that()
            .resideInAPackage("hireline.core..")
            .should(notBeNamedAfterAPlatformTypeTheyDependOn())
            .check(hireline)
    }

    private fun notConstructGenericRuntimeExceptions() =
        condition("not construct IllegalArgumentException or IllegalStateException") {
            origin,
            events ->
            origin.constructorCallsFromSelf
                .filter { call ->
                    call.targetOwner.isAssignableTo(IllegalArgumentException::class.java) ||
                        call.targetOwner.isAssignableTo(IllegalStateException::class.java)
                }
                .forEach { call -> events.violate(call, call.description) }
        }

    private fun notCallWallClockDirectly() =
        condition("not call wall-clock time APIs directly") { origin, events ->
            origin.methodCallsFromSelf
                .filter { call ->
                    (call.targetOwner.fullName in WALL_CLOCK_TYPES && call.name == "now") ||
                        (call.targetOwner.isEquivalentTo(System::class.java) &&
                            call.name == "currentTimeMillis")
                }
                .forEach { call -> events.violate(call, call.description) }
        }

    private fun followAggregateInvariants() =
        condition("have no public constructors and override equals and hashCode") { origin, events
            ->
            val publicConstructors =
                origin.constructors.filter { ctor ->
                    ctor.modifiers.contains(JavaModifier.PUBLIC) &&
                        !ctor.modifiers.contains(JavaModifier.SYNTHETIC)
                }
            if (publicConstructors.isNotEmpty()) {
                events.violate(origin, "${origin.fullName} exposes a public constructor")
            }
            if (origin.findMethod("equals", Any::class.java) == null) {
                events.violate(origin, "${origin.fullName} must override equals(Any?)")
            }
            if (origin.findMethod("hashCode") == null) {
                events.violate(origin, "${origin.fullName} must override hashCode()")
            }
        }

    private fun notBeNamedAfterAPlatformTypeTheyDependOn() =
        condition("not be named after a platform type they depend on") { origin, events ->
            origin.directDependenciesFromSelf
                .map { it.targetClass.baseComponentType }
                .filter { it.isIn("hireline.platform..") && it.isTopLevelClass }
                .filter { origin.isNamedAfter(it) }
                .distinct()
                .forEach { platformType ->
                    events.violate(
                        origin,
                        "${origin.fullName} is named after ${platformType.fullName}; name what the class is or where its data comes from",
                    )
                }
        }

    private fun JavaClass.isNamedAfter(other: JavaClass): Boolean =
        simpleName.startsWith(other.simpleName) &&
            simpleName.getOrNull(other.simpleName.length)?.isLowerCase() != true

    companion object {
        private val WALL_CLOCK_TYPES =
            setOf(
                "java.time.Instant",
                "java.time.LocalDateTime",
                "java.time.LocalDate",
                "java.time.ZonedDateTime",
                "java.time.OffsetDateTime",
            )
        private val notMainKt =
            predicate("not hireline.MainKt") { it.fullName != "hireline.MainKt" }
        private val notSharedKernelId =
            predicate("not hireline.core.sharedkernel.Id") { !it.isEquivalentTo(Id::class.java) }
        private val isEnumClass = predicate("an enum class") { it.isEnum }
    }
}
