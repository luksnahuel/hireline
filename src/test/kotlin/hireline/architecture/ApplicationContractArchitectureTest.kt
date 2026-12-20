package hireline.architecture

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaGenericArrayType
import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.core.domain.JavaParameterizedType
import com.tngtech.archunit.core.domain.JavaType
import com.tngtech.archunit.core.domain.JavaWildcardType
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import hireline.architecture.HirelineArchitecture.APP_MODELS_PACKAGES
import hireline.architecture.HirelineArchitecture.APP_PACKAGES
import hireline.architecture.HirelineArchitecture.DOMAIN_PACKAGES
import hireline.architecture.HirelineArchitecture.GENERATED_JOOQ
import hireline.architecture.HirelineArchitecture.QUERY_HANDLER_PACKAGES
import hireline.architecture.HirelineArchitecture.condition
import hireline.architecture.HirelineArchitecture.hireline
import hireline.architecture.HirelineArchitecture.isAggregate
import hireline.architecture.HirelineArchitecture.isConcreteClass
import hireline.architecture.HirelineArchitecture.isIn
import hireline.architecture.HirelineArchitecture.predicate
import hireline.architecture.HirelineArchitecture.repositoryInterfaces
import hireline.architecture.HirelineArchitecture.violate
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import hireline.platform.bus.Query
import hireline.platform.bus.QueryHandler
import kotlinx.serialization.Serializable
import org.junit.jupiter.api.Test

class ApplicationContractArchitectureTest {
    @Test
    fun `commands and queries never expose domain types in fields or return types`() {
        classes()
            .that()
            .resideInAPackage(APP_PACKAGES)
            .and(isCommandOrQuery)
            .should(notExposeDomainTypes())
            .check(hireline)
    }

    @Test
    fun `DTOs are annotated Serializable, live in models packages, and never expose domain types`() {
        classes()
            .that()
            .resideInAnyPackage(APP_PACKAGES, "hireline.platform.bus..")
            .and()
            .haveSimpleNameEndingWith("Dto")
            .should()
            .beAnnotatedWith(Serializable::class.java)
            .check(hireline)

        classes()
            .that()
            .resideInAPackage(APP_PACKAGES)
            .and()
            .haveSimpleNameEndingWith("Dto")
            .should(resideInModelsAndNotExposeDomainTypes())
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

    private fun notExposeDomainTypes() =
        condition("not expose domain types in fields or return types") { origin, events ->
            checkNoDomainTypeFields(origin, events)

            origin.interfaces
                .filter { iface ->
                    val raw = iface.toErasure()
                    raw.isEquivalentTo(Command::class.java) || raw.isEquivalentTo(Query::class.java)
                }
                .forEach { iface ->
                    referencedClasses(iface)
                        .filter { it.isIn(DOMAIN_PACKAGES) }
                        .forEach { domainClass ->
                            events.violate(
                                origin,
                                "${origin.fullName} returns domain type ${domainClass.fullName}",
                            )
                        }
                }

            origin.methods
                .filterNot { it.modifiers.contains(JavaModifier.SYNTHETIC) }
                .forEach { method ->
                    referencedClasses(method.returnType)
                        .filter { it.isIn(DOMAIN_PACKAGES) }
                        .forEach { domainClass ->
                            events.violate(
                                method,
                                "${origin.fullName}.${method.name}() returns domain type ${domainClass.fullName}",
                            )
                        }
                }
        }

    private fun resideInModelsAndNotExposeDomainTypes() =
        condition("reside in app.*.models and not expose domain types") { origin, events ->
            if (!origin.isIn(APP_MODELS_PACKAGES)) {
                events.violate(origin, "${origin.fullName} must reside in $APP_MODELS_PACKAGES")
            }
            checkNoDomainTypeFields(origin, events)
        }

    private fun checkNoDomainTypeFields(origin: JavaClass, events: ConditionEvents) {
        origin.allFields
            .filterNot { it.modifiers.contains(JavaModifier.SYNTHETIC) }
            .forEach { field ->
                referencedClasses(field.type)
                    .filter { it.isIn(DOMAIN_PACKAGES) }
                    .forEach { domainClass ->
                        events.violate(
                            field,
                            "${origin.fullName}.${field.name} exposes domain type ${domainClass.fullName}",
                        )
                    }
            }
    }

    private fun bePureReadQueryHandler() =
        condition(
            "reside in infrastructure.queries, end with Handler, and not depend on aggregates or repositories",
        ) { origin, events ->
            if (!origin.isIn(QUERY_HANDLER_PACKAGES)) {
                events.violate(origin, "${origin.fullName} must reside in $QUERY_HANDLER_PACKAGES")
            }
            if (!origin.simpleName.endsWith("Handler")) {
                events.violate(origin, "${origin.fullName} must end with Handler")
            }
            origin.directDependenciesFromSelf.forEach { dep ->
                val target = dep.targetClass.baseComponentType
                val enclosing = target.enclosingClass.orElse(null)
                val forbidden =
                    isAggregate.test(target) ||
                        (enclosing != null && isAggregate.test(enclosing)) ||
                        target in repositoryInterfaces ||
                        (!target.isIn(GENERATED_JOOQ) && target.simpleName.startsWith("Jooq"))
                if (forbidden) {
                    events.violate(
                        dep,
                        "Pure-read QueryHandler ${origin.fullName} must not depend on aggregate or repository ${target.fullName}",
                    )
                }
            }
        }

    private fun beNestedInsideCommandInApp() =
        condition("reside in core.*.app as nested Handler inside its Command") { origin, events ->
            if (!origin.isIn(APP_PACKAGES)) {
                events.violate(origin, "${origin.fullName} must reside in $APP_PACKAGES")
            }
            if (origin.simpleName != "Handler") {
                events.violate(origin, "${origin.fullName} must be named Handler")
            }
            val enclosing = origin.enclosingClass.orElse(null)
            if (enclosing == null || !enclosing.isAssignableTo(Command::class.java)) {
                events.violate(origin, "${origin.fullName} must be nested inside a Command class")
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

    companion object {
        private val isCommandOrQuery =
            predicate("a Command or Query") { input ->
                !input.isInterface &&
                    (input.isAssignableTo(Command::class.java) ||
                        input.isAssignableTo(Query::class.java))
            }
    }
}
