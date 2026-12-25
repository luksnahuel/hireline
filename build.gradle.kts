import nu.studer.gradle.jooq.JooqGenerate
import org.flywaydb.core.Flyway
import org.jooq.meta.jaxb.Logging
import org.jooq.meta.kotlin.*
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

buildscript {
    dependencies {
        classpath(libs.testcontainers.postgresql)
        classpath(libs.flyway.core)
        classpath(libs.flyway.postgresql)
        classpath(libs.postgresql)
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktfmt)
    alias(libs.plugins.jooq)
    application
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
}

application {
    mainClass = "hireline.MainKt"
}

ktfmt {
    kotlinLangStyle()
}

val eval: SourceSet =
    sourceSets.create("eval") {
        compileClasspath += sourceSets.main.get().output
        runtimeClasspath += sourceSets.main.get().output
    }

configurations[eval.implementationConfigurationName].extendsFrom(
    configurations.implementation.get(),
)

configurations[eval.runtimeOnlyConfigurationName].extendsFrom(configurations.runtimeOnly.get())

dependencies {
    implementation(libs.javalin)
    implementation(libs.postgresql)
    implementation(libs.hikaricp)
    implementation(libs.flyway.core)
    implementation(libs.dotenv)
    implementation(libs.jooq)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.jsoup)
    implementation(libs.uuid.creator)
    jooqGenerator(libs.postgresql)
    runtimeOnly(libs.flyway.postgresql)
    implementation(libs.slf4j.api)
    runtimeOnly(libs.logback.classic)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.archunit)
    testImplementation(libs.logback.classic)
    testImplementation(eval.output)
}

jooq {
    version = libs.versions.jooq.get()

    configurations {
        create("main") {
            generateSchemaSourceOnCompilation = false

            jooqConfiguration {
                logging = Logging.WARN
                jdbc { driver = "org.postgresql.Driver" }
                generator {
                    database {
                        name = "org.jooq.meta.postgres.PostgresDatabase"
                        inputSchema = "public"
                        excludes = "flyway_schema_history"
                        forcedTypes {
                            forcedType {
                                userType = "hireline.platform.embeddings.Embedding"
                                binding = "hireline.platform.embeddings.jooq.EmbeddingBinding"
                                includeTypes = "(?i:(public\\.)?vector(\\(\\d+\\))?)"
                            }
                        }
                    }
                    generate { isRoutines = false }
                    target {
                        packageName = "hireline.infrastructure.jooq.generated"
                        directory = "src/generated/jooq"
                    }
                }
            }
        }
    }
}

val migrations = layout.projectDirectory.dir("src/main/resources/db/migration")

tasks.named<JooqGenerate>("generateJooq") {
    inputs.dir(migrations)
    val jdbc = jooq.configurations.getByName("main").jooqConfiguration.jdbc
    lateinit var postgres: PostgreSQLContainer
    doFirst {
        postgres =
            PostgreSQLContainer(
                DockerImageName.parse(libs.versions.pgvector.image.get())
                    .asCompatibleSubstituteFor("postgres"),
            )
        postgres.start()
        Flyway.configure(Flyway::class.java.classLoader)
            .dataSource(postgres.jdbcUrl, postgres.username, postgres.password)
            .locations("filesystem:${migrations.asFile}")
            .load()
            .migrate()
        jdbc.url = postgres.jdbcUrl
        jdbc.user = postgres.username
        jdbc.password = postgres.password
    }
    doLast { postgres.stop() }
}

tasks.withType<Test>().configureEach {
    outputs.doNotCacheIf("tests always run") { true }
}

fun Test.configureTestOutput() {
    testLogging { events("passed", "skipped", "failed") }
    addTestListener(
        object : TestListener {
            override fun beforeSuite(suite: TestDescriptor) {}

            override fun beforeTest(testDescriptor: TestDescriptor) {}

            override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {}

            override fun afterSuite(suite: TestDescriptor, result: TestResult) {
                if (suite.parent == null) {
                    val count = result.testCount
                    println(
                        "Results: ${result.resultType} ($count tests, " +
                            "${result.successfulTestCount} passed, " +
                            "${result.failedTestCount} failed, " +
                            "${result.skippedTestCount} skipped)",
                    )
                    if (count == 0L) {
                        throw GradleException("No tests were executed")
                    }
                }
            }
        },
    )
}

fun Test.configureHarnessInputs() {
    inputs
        .file(layout.projectDirectory.file("AGENTS.md"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs
        .file(layout.projectDirectory.file("CLAUDE.md"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(layout.projectDirectory.dir("docs")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(layout.projectDirectory.dir("evals")).withPathSensitivity(PathSensitivity.RELATIVE)
}

tasks.register<Test>("fastTest") {
    description = "Runs fast tests (excluding slow tests) with no Docker dependency."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { excludeTags("slow") }
    configureHarnessInputs()
    configureTestOutput()
}

tasks.register<Test>("slowTest") {
    description = "Runs slow tests (tagged @Tag(\"slow\")) requiring Docker/Postgres."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("slow") }
    systemProperty("pgvectorImage", libs.versions.pgvector.image.get())
    configureHarnessInputs()
    configureTestOutput()
}

tasks.test {
    useJUnitPlatform()
    systemProperty("pgvectorImage", libs.versions.pgvector.image.get())
    configureHarnessInputs()
    configureTestOutput()
}

tasks.register<JavaExec>("evalSearch") {
    description = "Scores the posting search against evals/search-questions.json."
    group = "evaluation"
    classpath = eval.runtimeClasspath
    mainClass = "hireline.evals.search.SearchEvalMain"
    args("evals/search-questions.json")
}

tasks.check {
    dependsOn(tasks.ktfmtCheck)
}
