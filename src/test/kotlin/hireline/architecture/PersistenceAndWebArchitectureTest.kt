package hireline.architecture

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaMethod
import com.tngtech.archunit.core.domain.JavaMethodCall
import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import hireline.architecture.HirelineArchitecture.DOMAIN_PACKAGES
import hireline.architecture.HirelineArchitecture.GENERATED_JOOQ_RECORDS
import hireline.architecture.HirelineArchitecture.GENERATED_JOOQ_TABLES
import hireline.architecture.HirelineArchitecture.GENERATED_JOOQ_TABLES_INDEX
import hireline.architecture.HirelineArchitecture.REPOSITORY_PACKAGES
import hireline.architecture.HirelineArchitecture.TABLE_OWNERS
import hireline.architecture.HirelineArchitecture.checkErrorHierarchy
import hireline.architecture.HirelineArchitecture.component
import hireline.architecture.HirelineArchitecture.condition
import hireline.architecture.HirelineArchitecture.findMethod
import hireline.architecture.HirelineArchitecture.hireline
import hireline.architecture.HirelineArchitecture.hirelineTests
import hireline.architecture.HirelineArchitecture.isIn
import hireline.architecture.HirelineArchitecture.notInGeneratedJooq
import hireline.architecture.HirelineArchitecture.predicate
import hireline.architecture.HirelineArchitecture.repositoryInterfaces
import hireline.architecture.HirelineArchitecture.violate
import hireline.core.sharedkernel.DomainError
import hireline.platform.errors.UpstreamError
import io.javalin.config.RoutesConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PersistenceAndWebArchitectureTest {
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
        val missing = repositoryInterfaces.flatMap { repo ->
            val plural = repo.simpleName
            listOf("${plural}ContractTest", "Memory${plural}Test", "Jooq${plural}Test")
                .filterNot { it in testNames }
                .map { "${repo.fullName} missing $it" }
        }
        assertEquals(emptyList<String>(), missing, "Missing repository test-pyramid coverage")
    }

    @Test
    fun `platform errors extend UpstreamError and follow the Error naming rule`() {
        checkErrorHierarchy("hireline.platform..", UpstreamError::class.java)
    }

    @Test
    fun `http Controllers reside in http controllers and expose registerRoutes`() {
        classes()
            .that()
            .resideInAPackage("hireline..")
            .and(notInGeneratedJooq)
            .and()
            .haveSimpleNameEndingWith("Controller")
            .should(resideInHttpControllersAndRegisterRoutes())
            .check(hireline)
    }

    @Test
    fun `only HttpApi resides in root http`() {
        classes()
            .that()
            .resideInAPackage("hireline.http")
            .and()
            .areTopLevelClasses()
            .should()
            .haveSimpleName("HttpApi")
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

    private fun resideInRepositoriesAndImplementDomainPort() =
        condition("reside in infrastructure.repositories and implement a domain interface") {
            origin,
            events ->
            if (!origin.isIn(REPOSITORY_PACKAGES)) {
                events.violate(origin, "${origin.fullName} must reside in $REPOSITORY_PACKAGES")
            }
            if (origin.allRawInterfaces.none { it.isIn(DOMAIN_PACKAGES) }) {
                events.violate(
                    origin,
                    "${origin.fullName} must implement a repository interface from $DOMAIN_PACKAGES",
                )
            }
        }

    private fun haveDeclaredTableOwner() =
        condition("have a declared component owner in TABLE_OWNERS") { origin, events ->
            if (origin.simpleName !in TABLE_OWNERS) {
                events.violate(
                    origin,
                    "Generated jOOQ table ${origin.fullName} has no owner declared in HirelineArchitecture.TABLE_OWNERS",
                )
            }
        }

    private fun accessOnlyOwnComponentJooqTables() =
        condition("access only its own component's jOOQ tables") { origin, events ->
            val component = origin.component
            fun checkOwner(subject: Any, tableName: String, target: String) {
                val owner = TABLE_OWNERS[tableName]
                if (owner != component) {
                    events.violate(
                        subject,
                        "${origin.fullName} (component '$component') accesses $target owned by '${owner ?: "unowned"}'",
                    )
                }
            }
            origin.directDependenciesFromSelf
                .filter { it.targetClass.baseComponentType.isIn("$GENERATED_JOOQ_TABLES..") }
                .forEach { dep ->
                    val tableName = tableNameOf(dep.targetClass.baseComponentType) ?: return@forEach
                    checkOwner(dep, tableName, "jOOQ table '$tableName'")
                }
            origin.fieldAccessesFromSelf
                .filter { it.targetOwner.fullName == GENERATED_JOOQ_TABLES_INDEX }
                .forEach { access ->
                    checkOwner(access, access.target.rawType.simpleName, "Tables.${access.name}")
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

    private fun notParseDatabaseEnumsWithDomainErrors() =
        condition(
            "not call DomainError-constructing methods on domain enums when mapping DB rows",
        ) { origin, events ->
            origin.methodCallsFromSelf.forEach { call ->
                val owner = call.targetOwner
                val isDomainEnumOrCompanion =
                    owner.isIn(DOMAIN_PACKAGES) &&
                        (owner.isEnum || owner.enclosingClass.map { it.isEnum }.orElse(false))
                if (!isDomainEnumOrCompanion) return@forEach
                if (call.resolveTargets().any { constructsDomainError(it, mutableSetOf()) }) {
                    events.violate(
                        call,
                        "${origin.fullName} calls ${owner.simpleName}.${call.name} which throws DomainError; map DB enum columns with an exhaustive when throwing IllegalStateException",
                    )
                }
            }
        }

    private fun constructsDomainError(method: JavaMethod, visited: MutableSet<String>): Boolean {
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
                internalCall.resolveTargets().any { constructsDomainError(it, visited) }
            }
    }

    private fun JavaMethodCall.resolveTargets(): List<JavaMethod> =
        targetOwner.methods.filter {
            it.name == name && it.rawParameterTypes == target.rawParameterTypes
        }

    private fun haveProductionCallersForEveryDeclaredMethod() =
        condition("have at least one production caller for every declared method") { origin, events
            ->
            origin.methods
                .filterNot {
                    it.modifiers.contains(JavaModifier.SYNTHETIC) || it.name.endsWith("\$default")
                }
                .forEach { method ->
                    if (method.callsOfSelf.none { !it.originOwner.isIn(REPOSITORY_PACKAGES) }) {
                        events.violate(
                            method,
                            "Repository method ${origin.simpleName}.${method.name} has no production caller",
                        )
                    }
                }
        }

    private fun resideInHttpControllersAndRegisterRoutes() =
        condition("reside in hireline.http.controllers and declare registerRoutes(RoutesConfig)") {
            origin,
            events ->
            if (origin.packageName != "hireline.http.controllers") {
                events.violate(
                    origin,
                    "${origin.fullName} must reside in hireline.http.controllers",
                )
            }
            if (origin.findMethod("registerRoutes", RoutesConfig::class.java) == null) {
                events.violate(
                    origin,
                    "${origin.fullName} must expose registerRoutes(RoutesConfig)",
                )
            }
        }

    private fun redactSecretFieldsInToString() =
        condition("override toString() without reading secret fields") { origin, events ->
            val secretFields =
                origin.fields
                    .filterNot { it.modifiers.contains(JavaModifier.SYNTHETIC) }
                    .filter { SECRET_FIELD_REGEX.containsMatchIn(it.name) }
            if (secretFields.isEmpty()) return@condition
            val toStringMethod = origin.findMethod("toString")
            if (toStringMethod == null) {
                events.violate(
                    origin,
                    "${origin.fullName} declares secret fields ${secretFields.map { it.name }} and must override toString()",
                )
                return@condition
            }
            val secretNames = secretFields.map { it.name }.toSet()
            val secretGetters =
                secretNames.map { "get${it.replaceFirstChar(Char::uppercase)}" }.toSet()
            toStringMethod.fieldAccesses
                .filter { it.targetOwner == origin && it.name in secretNames }
                .forEach {
                    events.violate(
                        it,
                        "${origin.fullName}.toString() reads secret field '${it.name}'",
                    )
                }
            toStringMethod.methodCallsFromSelf
                .filter { it.targetOwner == origin && it.name in secretGetters }
                .forEach {
                    events.violate(
                        it,
                        "${origin.fullName}.toString() invokes secret getter '${it.name}()'",
                    )
                }
        }

    companion object {
        private val SECRET_FIELD_REGEX = Regex("(?i)(password|apikey|secret|token|credential)")
        private val isTopLevelClass = predicate("a top-level class") { !it.isNestedClass }
        private val isRepositoryInterface =
            predicate("a domain repository interface") { it in repositoryInterfaces }
    }
}
