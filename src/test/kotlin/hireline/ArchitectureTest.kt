package hireline

import com.tngtech.archunit.base.DescribedPredicate
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaFieldAccess
import com.tngtech.archunit.core.domain.JavaGenericArrayType
import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.core.domain.JavaParameterizedType
import com.tngtech.archunit.core.domain.JavaType
import com.tngtech.archunit.core.domain.JavaWildcardType
import com.tngtech.archunit.core.domain.PackageMatcher
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import hireline.core.sharedkernel.DomainError
import hireline.platform.bus.Bus
import hireline.platform.bus.Command
import hireline.platform.bus.Query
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
                    "itself, the bus, platform errors, app contracts, shared kernel errors and libraries",
                ) { _, target ->
                    target.isIn("hireline.webapi..") ||
                        target.isIn("hireline.platform.bus..") ||
                        target.isIn("hireline.platform.errors..") ||
                        target.isIn("hireline.core.*.app..") ||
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
            .resideInAPackage("hireline.core.*.domain..")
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
    fun `domain mutating methods never return Boolean`() {
        classes()
            .that()
            .resideInAPackage("hireline.core.*.domain..")
            .should(notReturnBooleanFromStateMutatingMethods())
            .check(hireline)
    }

    @Test
    fun `aggregates hide constructors and override equals and hashCode`() {
        classes()
            .that()
            .resideInAPackage("hireline.core.*.domain..")
            .and(isAggregate)
            .should(followAggregateInvariants())
            .check(hireline)
    }

    @Test
    fun `core errors extend DomainError and follow the Error naming rule`() {
        classes()
            .that()
            .resideInAPackage("hireline.core..")
            .and()
            .haveSimpleNameEndingWith("Error")
            .should()
            .beAssignableTo(DomainError::class.java)
            .check(hireline)

        classes()
            .that()
            .areAssignableTo(DomainError::class.java)
            .should()
            .haveSimpleNameEndingWith("Error")
            .check(hireline)

        noClasses()
            .that()
            .resideInAPackage("hireline.core..")
            .should()
            .haveSimpleNameEndingWith("Exception")
            .check(hireline)
    }

    @Test
    fun `commands and queries never expose domain types in fields or return types`() {
        classes()
            .that()
            .resideInAPackage("hireline.core.*.app..")
            .and(isCommandOrQuery)
            .should(notExposeDomainTypes())
            .check(hireline)
    }

    @Test
    fun `Jooq repositories reside in infrastructure repositories and implement a domain interface`() {
        classes()
            .that()
            .resideInAPackage("hireline..")
            .and(notInGeneratedJooq)
            .and()
            .haveSimpleNameStartingWith("Jooq")
            .should(resideInRepositoriesAndImplementDomainPort())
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

    companion object {
        private const val SHARED_KERNEL = "hireline.core.sharedkernel.."
        private const val GENERATED_JOOQ = "hireline.infrastructure.jooq.generated.."
        private const val DOMAIN_PACKAGES = "hireline.core.*.domain.."
        private const val REPOSITORY_PACKAGES = "hireline.core.*.infrastructure.repositories.."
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
        private val WALL_CLOCK_TYPES =
            setOf(
                "java.time.Instant",
                "java.time.LocalDateTime",
                "java.time.LocalDate",
                "java.time.ZonedDateTime",
                "java.time.OffsetDateTime",
            )
        private val FORBIDDEN_PLATFORM_CONTRACT_PACKAGES =
            listOf(
                "java.net.http..",
                "io.javalin..",
                "org.jooq..",
                "com.zaxxer.hikari..",
                "org.flywaydb..",
            )

        private val hireline =
            ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("hireline")

        private val notInGeneratedJooq =
            object : DescribedPredicate<JavaClass>("not in generated jOOQ") {
                override fun test(input: JavaClass) = !input.isIn(GENERATED_JOOQ)
            }

        private val notMainKt =
            object : DescribedPredicate<JavaClass>("not hireline.MainKt") {
                override fun test(input: JavaClass) = input.fullName != "hireline.MainKt"
            }

        private val isAggregate =
            object : DescribedPredicate<JavaClass>("an aggregate declaring snapshot()") {
                override fun test(input: JavaClass) =
                    !input.isInterface &&
                        !input.modifiers.contains(JavaModifier.ABSTRACT) &&
                        input.methods.any {
                            it.name == "snapshot" && it.rawParameterTypes.isEmpty()
                        }
            }

        private val isCommandOrQuery =
            object : DescribedPredicate<JavaClass>("a Command or Query") {
                override fun test(input: JavaClass) =
                    !input.isInterface &&
                        (input.isAssignableTo(Command::class.java) ||
                            input.isAssignableTo(Query::class.java))
            }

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

        private fun notConstructGenericRuntimeExceptions() =
            object :
                ArchCondition<JavaClass>(
                    "not construct IllegalArgumentException or IllegalStateException",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    origin.constructorCallsFromSelf
                        .filter { call ->
                            call.targetOwner.isAssignableTo(IllegalArgumentException::class.java) ||
                                call.targetOwner.isAssignableTo(IllegalStateException::class.java)
                        }
                        .forEach { call ->
                            events.add(SimpleConditionEvent.violated(call, call.description))
                        }
                }
            }

        private fun notCallWallClockDirectly() =
            object : ArchCondition<JavaClass>("not call wall-clock time APIs directly") {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    origin.methodCallsFromSelf
                        .filter { call ->
                            (call.targetOwner.fullName in WALL_CLOCK_TYPES && call.name == "now") ||
                                (call.targetOwner.isEquivalentTo(System::class.java) &&
                                    call.name == "currentTimeMillis")
                        }
                        .forEach { call ->
                            events.add(SimpleConditionEvent.violated(call, call.description))
                        }
                }
            }

        private fun notReturnBooleanFromStateMutatingMethods() =
            object :
                ArchCondition<JavaClass>(
                    "not return Boolean from any state-mutating non-constructor method",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    origin.methods
                        .filterNot { it.modifiers.contains(JavaModifier.SYNTHETIC) }
                        .filter { method ->
                            method.rawReturnType.isEquivalentTo(Boolean::class.javaPrimitiveType) ||
                                method.rawReturnType.isEquivalentTo(Boolean::class.javaObjectType)
                        }
                        .filter { method ->
                            method.fieldAccesses.any { access ->
                                access.accessType == JavaFieldAccess.AccessType.SET
                            }
                        }
                        .forEach { method ->
                            events.add(
                                SimpleConditionEvent.violated(
                                    method,
                                    "${origin.fullName}.${method.name}() mutates a field and returns Boolean; return Unit or an explicit domain outcome",
                                ),
                            )
                        }
                }
            }

        private fun followAggregateInvariants() =
            object :
                ArchCondition<JavaClass>(
                    "have no public constructors and override equals and hashCode",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    val publicConstructors =
                        origin.constructors.filter { ctor ->
                            ctor.modifiers.contains(JavaModifier.PUBLIC) &&
                                !ctor.modifiers.contains(JavaModifier.SYNTHETIC)
                        }
                    if (publicConstructors.isNotEmpty()) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} exposes a public constructor",
                            ),
                        )
                    }
                    val hasEquals =
                        origin.methods.any { method ->
                            method.name == "equals" &&
                                method.rawParameterTypes.size == 1 &&
                                method.rawParameterTypes[0].isEquivalentTo(Any::class.java)
                        }
                    if (!hasEquals) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must override equals(Any?)",
                            ),
                        )
                    }
                    val hasHashCode =
                        origin.methods.any { method ->
                            method.name == "hashCode" && method.rawParameterTypes.isEmpty()
                        }
                    if (!hasHashCode) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must override hashCode()",
                            ),
                        )
                    }
                }
            }

        private fun notExposeDomainTypes() =
            object : ArchCondition<JavaClass>("not expose domain types in fields or return types") {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    origin.allFields
                        .filterNot { it.modifiers.contains(JavaModifier.SYNTHETIC) }
                        .forEach { field ->
                            referencedClasses(field.type)
                                .filter { it.isIn(DOMAIN_PACKAGES) }
                                .forEach { domainClass ->
                                    events.add(
                                        SimpleConditionEvent.violated(
                                            field,
                                            "${origin.fullName}.${field.name} exposes domain type ${domainClass.fullName}",
                                        ),
                                    )
                                }
                        }

                    origin.interfaces
                        .filter { iface ->
                            val raw = iface.toErasure()
                            raw.isEquivalentTo(Command::class.java) ||
                                raw.isEquivalentTo(Query::class.java)
                        }
                        .forEach { iface ->
                            referencedClasses(iface)
                                .filter { it.isIn(DOMAIN_PACKAGES) }
                                .forEach { domainClass ->
                                    events.add(
                                        SimpleConditionEvent.violated(
                                            origin,
                                            "${origin.fullName} returns domain type ${domainClass.fullName}",
                                        ),
                                    )
                                }
                        }

                    origin.methods
                        .filterNot { it.modifiers.contains(JavaModifier.SYNTHETIC) }
                        .forEach { method ->
                            referencedClasses(method.returnType)
                                .filter { it.isIn(DOMAIN_PACKAGES) }
                                .forEach { domainClass ->
                                    events.add(
                                        SimpleConditionEvent.violated(
                                            method,
                                            "${origin.fullName}.${method.name}() returns domain type ${domainClass.fullName}",
                                        ),
                                    )
                                }
                        }
                }
            }

        private fun resideInRepositoriesAndImplementDomainPort() =
            object :
                ArchCondition<JavaClass>(
                    "reside in infrastructure.repositories and implement a domain interface",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    if (!origin.isIn(REPOSITORY_PACKAGES)) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must reside in $REPOSITORY_PACKAGES",
                            ),
                        )
                    }
                    val implementsDomainInterface =
                        origin.allRawInterfaces.any { it.isIn(DOMAIN_PACKAGES) }
                    if (!implementsDomainInterface) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must implement a repository interface from $DOMAIN_PACKAGES",
                            ),
                        )
                    }
                }
            }

        private fun referencedClasses(type: JavaType): List<JavaClass> =
            when (type) {
                is JavaClass -> listOf(type.baseComponentType)
                is JavaParameterizedType ->
                    listOf(type.toErasure().baseComponentType) +
                        type.actualTypeArguments.flatMap(::referencedClasses)
                is JavaGenericArrayType -> referencedClasses(type.componentType)
                is JavaWildcardType ->
                    type.upperBounds.flatMap(::referencedClasses) +
                        type.lowerBounds.flatMap(::referencedClasses)
                else -> emptyList()
            }
    }
}
