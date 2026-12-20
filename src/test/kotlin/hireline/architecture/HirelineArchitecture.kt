package hireline.architecture

import com.tngtech.archunit.base.DescribedPredicate
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.domain.JavaMethod
import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.core.domain.PackageMatcher
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses

object HirelineArchitecture {
    const val SHARED_KERNEL = "hireline.core.sharedkernel.."
    const val GENERATED_JOOQ = "hireline.infrastructure.jooq.generated.."
    const val GENERATED_JOOQ_TABLES = "hireline.infrastructure.jooq.generated.tables"
    const val GENERATED_JOOQ_RECORDS = "hireline.infrastructure.jooq.generated.tables.records"
    const val GENERATED_JOOQ_TABLES_INDEX = "hireline.infrastructure.jooq.generated.Tables"
    const val DOMAIN_PACKAGES = "hireline.core.*.domain.."
    const val APP_PACKAGES = "hireline.core.*.app.."
    const val APP_MODELS_PACKAGES = "hireline.core.*.app.*.models"
    const val QUERY_HANDLER_PACKAGES = "hireline.core.*.infrastructure.queries"
    const val REPOSITORY_PACKAGES = "hireline.core.*.infrastructure.repositories.."

    val TABLE_OWNERS =
        mapOf(
            "Conversations" to "chat",
            "Messages" to "chat",
            "Postings" to "postings",
            "PostingChunks" to "postings",
        )

    val hireline: JavaClasses by lazy {
        ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("hireline")
    }

    val hirelineTests: JavaClasses by lazy {
        ClassFileImporter()
            .withImportOption(ImportOption.Predefined.ONLY_INCLUDE_TESTS)
            .importPackages("hireline")
    }

    val repositoryInterfaces: Set<JavaClass> by lazy {
        hireline
            .filter { clazz ->
                !clazz.isIn(GENERATED_JOOQ) && clazz.simpleName.startsWith("Jooq")
            }
            .flatMap { it.allRawInterfaces }
            .filter { it.isIn(DOMAIN_PACKAGES) }
            .toSet()
    }

    val notInGeneratedJooq = predicate("not in generated jOOQ") { !it.isIn(GENERATED_JOOQ) }

    val isConcreteClass =
        predicate("a concrete class") {
            !it.isInterface && !it.modifiers.contains(JavaModifier.ABSTRACT)
        }

    val isAggregate =
        predicate("an aggregate declaring snapshot()") {
            !it.isInterface &&
                !it.modifiers.contains(JavaModifier.ABSTRACT) &&
                it.findMethod("snapshot") != null
        }

    val JavaClass.component: String
        get() = packageName.split('.')[2]

    fun JavaClass.isIn(packagePattern: String): Boolean =
        PackageMatcher.of(packagePattern).matches(packageName)

    fun JavaClass.findMethod(name: String, vararg paramTypes: Class<*>): JavaMethod? =
        methods.firstOrNull { method ->
            method.name == name &&
                method.rawParameterTypes.size == paramTypes.size &&
                method.rawParameterTypes.zip(paramTypes).all { (actual, expected) ->
                    actual.isEquivalentTo(expected)
                }
        }

    fun checkErrorHierarchy(packagePattern: String, baseError: Class<*>) {
        classes()
            .that()
            .resideInAPackage(packagePattern)
            .and()
            .haveSimpleNameEndingWith("Error")
            .should()
            .beAssignableTo(baseError)
            .check(hireline)

        classes()
            .that()
            .areAssignableTo(baseError)
            .should()
            .haveSimpleNameEndingWith("Error")
            .check(hireline)

        noClasses()
            .that()
            .resideInAPackage(packagePattern)
            .should()
            .haveSimpleNameEndingWith("Exception")
            .check(hireline)
    }

    fun predicate(
        description: String,
        test: (JavaClass) -> Boolean,
    ): DescribedPredicate<JavaClass> =
        object : DescribedPredicate<JavaClass>(description) {
            override fun test(input: JavaClass) = test(input)
        }

    fun condition(
        description: String,
        check: (JavaClass, ConditionEvents) -> Unit,
    ): ArchCondition<JavaClass> =
        object : ArchCondition<JavaClass>(description) {
            override fun check(origin: JavaClass, events: ConditionEvents) = check(origin, events)
        }

    fun ConditionEvents.violate(item: Any, message: String) {
        add(SimpleConditionEvent.violated(item, message))
    }
}
