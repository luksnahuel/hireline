package hireline

import com.tngtech.archunit.base.DescribedPredicate
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaGenericArrayType
import com.tngtech.archunit.core.domain.JavaMethod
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
import hireline.core.sharedkernel.Id
import hireline.platform.bus.Bus
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import hireline.platform.bus.Query
import hireline.platform.bus.QueryHandler
import hireline.platform.errors.UpstreamError
import hireline.platform.time.Clock
import io.javalin.config.RoutesConfig
import kotlinx.serialization.Serializable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Tags
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest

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
    fun `an app layer depends only on its own component's domain and app, platform capability contracts, serialization, logging and the language`() {
        classes()
            .that()
            .resideInAPackage("hireline.core.*.app..")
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

    @Test
    fun `every generated jOOQ table has an owning component and components access only their own tables`() {
        classes()
            .that()
            .resideInAPackage(GENERATED_JOOQ_TABLES)
            .and(isTopLevelClass)
            .should(haveDeclaredTableOwner())
            .check(hireline)

        classes()
            .that()
            .resideInAPackage("hireline.core.*..")
            .should(accessOnlyOwnComponentJooqTables())
            .check(hireline)
    }

    @Test
    fun `DTOs are annotated Serializable, live in models packages, and never expose domain types`() {
        classes()
            .that()
            .resideInAnyPackage("hireline.core.*.app..", "hireline.platform.bus..")
            .and()
            .haveSimpleNameEndingWith("Dto")
            .should()
            .beAnnotatedWith(Serializable::class.java)
            .check(hireline)

        classes()
            .that()
            .resideInAPackage("hireline.core.*.app..")
            .and()
            .haveSimpleNameEndingWith("Dto")
            .should(resideInModelsAndNotExposeDomainTypes())
            .check(hireline)
    }

    @Test
    fun `Settings classes with secret fields override toString without reading those secrets`() {
        classes()
            .that()
            .resideInAPackage("hireline..")
            .and(notInGeneratedJooq)
            .and()
            .haveSimpleNameEndingWith("Settings")
            .should(redactSecretFieldsInToString())
            .check(hireline)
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
    fun `pure-read QueryHandlers reside in infrastructure queries and never depend on aggregates or repositories`() {
        classes()
            .that()
            .implement(QueryHandler::class.java)
            .and(isConcreteClass)
            .should(bePureReadQueryHandler())
            .check(hireline)
    }

    @Test
    fun `CommandHandlers reside as nested Handler classes inside their concrete Command in app`() {
        classes()
            .that()
            .implement(CommandHandler::class.java)
            .and(isConcreteClass)
            .should(beNestedInsideCommandInApp())
            .check(hireline)
    }

    @Test
    fun `platform errors extend UpstreamError and follow the Error naming rule`() {
        classes()
            .that()
            .resideInAPackage("hireline.platform..")
            .and()
            .haveSimpleNameEndingWith("Error")
            .should()
            .beAssignableTo(UpstreamError::class.java)
            .check(hireline)

        classes()
            .that()
            .areAssignableTo(UpstreamError::class.java)
            .should()
            .haveSimpleNameEndingWith("Error")
            .check(hireline)

        noClasses()
            .that()
            .resideInAPackage("hireline.platform..")
            .should()
            .haveSimpleNameEndingWith("Exception")
            .check(hireline)
    }

    @Test
    fun `webapi Controllers reside in root webapi and expose registerRoutes`() {
        classes()
            .that()
            .resideInAPackage("hireline..")
            .and(notInGeneratedJooq)
            .and()
            .haveSimpleNameEndingWith("Controller")
            .should(resideInRootWebApiAndRegisterRoutes())
            .check(hireline)
    }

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
    fun `Jooq repositories never invoke DomainError-throwing methods on domain enums`() {
        classes()
            .that()
            .resideInAPackage(REPOSITORY_PACKAGES)
            .and()
            .haveSimpleNameStartingWith("Jooq")
            .should(notParseDatabaseEnumsWithDomainErrors())
            .check(hireline)
    }

    @Test
    fun `every method declared on a domain repository interface is called by production code`() {
        assertTrue(repositoryInterfaces.isNotEmpty(), "Expected at least one domain repository")
        classes()
            .that(isRepositoryInterface)
            .should(haveProductionCallersForEveryDeclaredMethod())
            .check(hireline)
    }

    @Test
    fun `every domain repository has ContractTest, MemoryTest, and JooqTest`() {
        assertTrue(repositoryInterfaces.isNotEmpty(), "Expected at least one domain repository")
        assertTrue(hirelineTests.isNotEmpty(), "Expected test classes to be imported")
        val testNames = hirelineTests.map { it.simpleName }.toSet()
        val missing = mutableListOf<String>()
        for (repo in repositoryInterfaces) {
            val plural = repo.simpleName
            for (expected in
                listOf("${plural}ContractTest", "Memory${plural}Test", "Jooq${plural}Test")) {
                if (expected !in testNames) {
                    missing += "${repo.fullName} missing $expected"
                }
            }
        }
        assertEquals(emptyList<String>(), missing, "Missing repository test-pyramid coverage")
    }

    companion object {
        private const val SHARED_KERNEL = "hireline.core.sharedkernel.."
        private const val GENERATED_JOOQ = "hireline.infrastructure.jooq.generated.."
        private const val GENERATED_JOOQ_TABLES = "hireline.infrastructure.jooq.generated.tables"
        private const val GENERATED_JOOQ_RECORDS =
            "hireline.infrastructure.jooq.generated.tables.records"
        private const val GENERATED_JOOQ_TABLES_INDEX =
            "hireline.infrastructure.jooq.generated.Tables"
        private const val DOMAIN_PACKAGES = "hireline.core.*.domain.."
        private const val APP_MODELS_PACKAGES = "hireline.core.*.app.*.models"
        private const val QUERY_HANDLER_PACKAGES = "hireline.core.*.infrastructure.queries"
        private const val REPOSITORY_PACKAGES = "hireline.core.*.infrastructure.repositories.."
        private val TABLE_OWNERS =
            mapOf(
                "Conversations" to "chat",
                "Messages" to "chat",
                "Postings" to "postings",
                "PostingChunks" to "postings",
            )
        private val SECRET_FIELD_REGEX = Regex("(?i)(password|apikey|secret|token|credential)")
        private val SLOW_TEST_INFRA_CLASSES =
            setOf(
                "hireline.testsupport.testing.TestPostgres",
                "hireline.testsupport.testing.DbTestExtension",
                "hireline.testsupport.testing.DbTest",
                "hireline.testsupport.testing.ApiTest",
            )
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

        private val hirelineTests =
            ClassFileImporter()
                .withImportOption(ImportOption.Predefined.ONLY_INCLUDE_TESTS)
                .importPackages("hireline")

        private val repositoryInterfaces: Set<JavaClass> by lazy {
            hireline
                .filter { clazz ->
                    !clazz.isIn(GENERATED_JOOQ) && clazz.simpleName.startsWith("Jooq")
                }
                .flatMap { it.allRawInterfaces }
                .filter { it.isIn(DOMAIN_PACKAGES) }
                .toSet()
        }

        private val notInGeneratedJooq =
            object : DescribedPredicate<JavaClass>("not in generated jOOQ") {
                override fun test(input: JavaClass) = !input.isIn(GENERATED_JOOQ)
            }

        private val notMainKt =
            object : DescribedPredicate<JavaClass>("not hireline.MainKt") {
                override fun test(input: JavaClass) = input.fullName != "hireline.MainKt"
            }

        private val notSharedKernelId =
            object : DescribedPredicate<JavaClass>("not hireline.core.sharedkernel.Id") {
                override fun test(input: JavaClass) = !input.isEquivalentTo(Id::class.java)
            }

        private val isTopLevelClass =
            object : DescribedPredicate<JavaClass>("a top-level class") {
                override fun test(input: JavaClass) = !input.isNestedClass
            }

        private val isConcreteClass =
            object : DescribedPredicate<JavaClass>("a concrete class") {
                override fun test(input: JavaClass) =
                    !input.isInterface && !input.modifiers.contains(JavaModifier.ABSTRACT)
            }

        private val isEnumClass =
            object : DescribedPredicate<JavaClass>("an enum class") {
                override fun test(input: JavaClass) = input.isEnum
            }

        private val isRepositoryInterface =
            object : DescribedPredicate<JavaClass>("a domain repository interface") {
                override fun test(input: JavaClass) = input in repositoryInterfaces
            }

        private val notInTestSupport =
            object : DescribedPredicate<JavaClass>("not in hireline.testsupport") {
                override fun test(input: JavaClass) = !input.isIn("hireline.testsupport..")
            }

        private val isExecutableTestClass =
            object : DescribedPredicate<JavaClass>("a concrete JUnit test class") {
                override fun test(input: JavaClass) =
                    !input.isInterface &&
                        !input.modifiers.contains(JavaModifier.ABSTRACT) &&
                        !input.isAnonymousClass &&
                        !input.isLocalClass &&
                        input.allMethods.any {
                            it.isAnnotatedWith(Test::class.java) ||
                                it.isAnnotatedWith(ParameterizedTest::class.java)
                        }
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

        private fun haveDeclaredTableOwner() =
            object : ArchCondition<JavaClass>("have a declared component owner in TABLE_OWNERS") {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    if (origin.simpleName !in TABLE_OWNERS) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "Generated jOOQ table ${origin.fullName} has no owner declared in ArchitectureTest.TABLE_OWNERS",
                            ),
                        )
                    }
                }
            }

        private fun accessOnlyOwnComponentJooqTables() =
            object : ArchCondition<JavaClass>("access only its own component's jOOQ tables") {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    val component = origin.component
                    origin.directDependenciesFromSelf
                        .filter {
                            it.targetClass.baseComponentType.isIn("$GENERATED_JOOQ_TABLES..")
                        }
                        .forEach { dep ->
                            val target = dep.targetClass.baseComponentType
                            val tableName = tableNameOf(target) ?: return@forEach
                            val owner = TABLE_OWNERS[tableName]
                            if (owner != component) {
                                events.add(
                                    SimpleConditionEvent.violated(
                                        dep,
                                        "${origin.fullName} (component '$component') accesses jOOQ table '$tableName' owned by '${owner ?: "unowned"}'",
                                    ),
                                )
                            }
                        }

                    origin.fieldAccessesFromSelf
                        .filter { it.targetOwner.fullName == GENERATED_JOOQ_TABLES_INDEX }
                        .forEach { access ->
                            val tableName = access.target.rawType.simpleName
                            val owner = TABLE_OWNERS[tableName]
                            if (owner != component) {
                                events.add(
                                    SimpleConditionEvent.violated(
                                        access,
                                        "${origin.fullName} (component '$component') accesses Tables.${access.name} owned by '${owner ?: "unowned"}'",
                                    ),
                                )
                            }
                        }
                }
            }

        private fun tableNameOf(target: JavaClass): String? {
            val topLevel = generateSequence(target) { it.enclosingClass.orElse(null) }.last()
            return when (topLevel.packageName) {
                GENERATED_JOOQ_TABLES -> topLevel.simpleName
                GENERATED_JOOQ_RECORDS -> topLevel.simpleName.removeSuffix("Record")
                else -> null
            }
        }

        private fun resideInModelsAndNotExposeDomainTypes() =
            object :
                ArchCondition<JavaClass>("reside in app.*.models and not expose domain types") {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    if (!origin.isIn(APP_MODELS_PACKAGES)) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must reside in $APP_MODELS_PACKAGES",
                            ),
                        )
                    }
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
                }
            }

        private fun redactSecretFieldsInToString() =
            object : ArchCondition<JavaClass>("override toString() without reading secret fields") {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    val secretFields =
                        origin.fields
                            .filterNot { it.modifiers.contains(JavaModifier.SYNTHETIC) }
                            .filter { SECRET_FIELD_REGEX.containsMatchIn(it.name) }
                    if (secretFields.isEmpty()) return

                    val toStringMethod =
                        origin.methods.firstOrNull {
                            it.name == "toString" && it.rawParameterTypes.isEmpty()
                        }
                    if (toStringMethod == null) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} declares secret fields ${secretFields.map { it.name }} and must override toString()",
                            ),
                        )
                        return
                    }

                    val secretNames = secretFields.map { it.name }.toSet()
                    val secretGetters =
                        secretNames
                            .map { name -> "get${name.replaceFirstChar(Char::uppercase)}" }
                            .toSet()

                    toStringMethod.fieldAccesses
                        .filter { it.targetOwner == origin && it.name in secretNames }
                        .forEach { access ->
                            events.add(
                                SimpleConditionEvent.violated(
                                    access,
                                    "${origin.fullName}.toString() reads secret field '${access.name}'",
                                ),
                            )
                        }

                    toStringMethod.methodCallsFromSelf
                        .filter { it.targetOwner == origin && it.name in secretGetters }
                        .forEach { call ->
                            events.add(
                                SimpleConditionEvent.violated(
                                    call,
                                    "${origin.fullName}.toString() invokes secret getter '${call.name}()'",
                                ),
                            )
                        }
                }
            }

        private fun bePureReadQueryHandler() =
            object :
                ArchCondition<JavaClass>(
                    "reside in infrastructure.queries, end with Handler, and not depend on aggregates or repositories",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    if (!origin.isIn(QUERY_HANDLER_PACKAGES)) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must reside in $QUERY_HANDLER_PACKAGES",
                            ),
                        )
                    }
                    if (!origin.simpleName.endsWith("Handler")) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must end with Handler",
                            ),
                        )
                    }
                    origin.directDependenciesFromSelf.forEach { dep ->
                        val target = dep.targetClass.baseComponentType
                        val enclosing = target.enclosingClass.orElse(null)
                        val forbidden =
                            isAggregate.test(target) ||
                                (enclosing != null && isAggregate.test(enclosing)) ||
                                target in repositoryInterfaces ||
                                (!target.isIn(GENERATED_JOOQ) &&
                                    target.simpleName.startsWith("Jooq"))
                        if (forbidden) {
                            events.add(
                                SimpleConditionEvent.violated(
                                    dep,
                                    "Pure-read QueryHandler ${origin.fullName} must not depend on aggregate or repository ${target.fullName}",
                                ),
                            )
                        }
                    }
                }
            }

        private fun beNestedInsideCommandInApp() =
            object :
                ArchCondition<JavaClass>(
                    "reside in core.*.app as nested Handler inside its Command",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    if (!origin.isIn("hireline.core.*.app..")) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must reside in hireline.core.*.app..",
                            ),
                        )
                    }
                    if (origin.simpleName != "Handler") {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must be named Handler",
                            ),
                        )
                    }
                    val enclosing = origin.enclosingClass.orElse(null)
                    if (enclosing == null || !enclosing.isAssignableTo(Command::class.java)) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must be nested inside a Command class",
                            ),
                        )
                    }
                }
            }

        private fun resideInRootWebApiAndRegisterRoutes() =
            object :
                ArchCondition<JavaClass>(
                    "reside in root hireline.webapi and declare registerRoutes(RoutesConfig)",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    if (origin.packageName != "hireline.webapi") {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must reside in root hireline.webapi",
                            ),
                        )
                    }
                    val hasRegisterRoutes =
                        origin.methods.any { method ->
                            method.name == "registerRoutes" &&
                                method.rawParameterTypes.size == 1 &&
                                method.rawParameterTypes[0].isEquivalentTo(
                                    RoutesConfig::class.java,
                                )
                        }
                    if (!hasRegisterRoutes) {
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} must expose registerRoutes(RoutesConfig)",
                            ),
                        )
                    }
                }
            }

        private fun notRedirectStandardStreams() =
            object : ArchCondition<JavaClass>("not call System.setOut or System.setErr") {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    origin.methodCallsFromSelf
                        .filter { call ->
                            call.targetOwner.isEquivalentTo(System::class.java) &&
                                (call.name == "setOut" || call.name == "setErr")
                        }
                        .forEach { call ->
                            events.add(SimpleConditionEvent.violated(call, call.description))
                        }
                }
            }

        private fun tagSlowWhenUsingPostgresOrApiRuntime() =
            object :
                ArchCondition<JavaClass>(
                    "carry @Tag(\"slow\") when referencing TestPostgres, DbTest, or ApiTest",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    val usesSlowInfra =
                        origin.directDependenciesFromSelf.any {
                            it.targetClass.baseComponentType.fullName in SLOW_TEST_INFRA_CLASSES
                        } ||
                            origin.allRawSuperclasses.any {
                                it.fullName in SLOW_TEST_INFRA_CLASSES
                            }
                    if (!usesSlowInfra) return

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
                        events.add(
                            SimpleConditionEvent.violated(
                                origin,
                                "${origin.fullName} uses Postgres/API test infrastructure and must carry @Tag(\"slow\")",
                            ),
                        )
                    }
                }
            }

        private fun notParseDatabaseEnumsWithDomainErrors() =
            object :
                ArchCondition<JavaClass>(
                    "not call DomainError-constructing methods on domain enums when mapping DB rows",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    origin.methodCallsFromSelf.forEach { call ->
                        val owner = call.targetOwner
                        val isDomainEnumOrCompanion =
                            owner.isIn(DOMAIN_PACKAGES) &&
                                (owner.isEnum ||
                                    owner.enclosingClass.map { it.isEnum }.orElse(false))
                        if (!isDomainEnumOrCompanion) return@forEach

                        val targetMethods =
                            owner.methods.filter { method ->
                                method.name == call.name &&
                                    method.rawParameterTypes == call.target.rawParameterTypes
                            }
                        val throwsDomainError = targetMethods.any { method ->
                            constructsDomainError(method, mutableSetOf())
                        }
                        if (throwsDomainError) {
                            events.add(
                                SimpleConditionEvent.violated(
                                    call,
                                    "${origin.fullName} calls ${owner.simpleName}.${call.name} which throws DomainError; map DB enum columns with an exhaustive when throwing IllegalStateException",
                                ),
                            )
                        }
                    }
                }
            }

        private fun constructsDomainError(
            method: JavaMethod,
            visited: MutableSet<String>,
        ): Boolean {
            if (!visited.add(method.fullName)) return false
            if (
                method.constructorCallsFromSelf.any {
                    it.targetOwner.isAssignableTo(DomainError::class.java)
                }
            ) {
                return true
            }
            return method.methodCallsFromSelf
                .filter { it.targetOwner == method.owner }
                .any { internalCall ->
                    method.owner.methods
                        .filter {
                            it.name == internalCall.name &&
                                it.rawParameterTypes == internalCall.target.rawParameterTypes
                        }
                        .any { constructsDomainError(it, visited) }
                }
        }

        private fun haveProductionCallersForEveryDeclaredMethod() =
            object :
                ArchCondition<JavaClass>(
                    "have at least one production caller for every declared method",
                ) {
                override fun check(origin: JavaClass, events: ConditionEvents) {
                    origin.methods
                        .filterNot { it.modifiers.contains(JavaModifier.SYNTHETIC) }
                        .filterNot { it.name.endsWith("\$default") }
                        .forEach { method ->
                            val hasProductionCaller =
                                method.callsOfSelf.any { call ->
                                    !call.originOwner.isIn(REPOSITORY_PACKAGES)
                                }
                            if (!hasProductionCaller) {
                                events.add(
                                    SimpleConditionEvent.violated(
                                        method,
                                        "Repository method ${origin.simpleName}.${method.name} has no production caller",
                                    ),
                                )
                            }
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
