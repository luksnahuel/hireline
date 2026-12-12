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

dependencies {
    implementation(libs.javalin)
    implementation(libs.postgresql)
    implementation(libs.hikaricp)
    implementation(libs.flyway.core)
    implementation(libs.dotenv)
    implementation(libs.jooq)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.uuid.creator)
    jooqGenerator(libs.postgresql)
    runtimeOnly(libs.flyway.postgresql)
    implementation(libs.slf4j.api)
    runtimeOnly(libs.slf4j.simple)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.archunit)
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

tasks.test {
    useJUnitPlatform()
    systemProperty("pgvectorImage", libs.versions.pgvector.image.get())
    testLogging { events("passed", "skipped", "failed") }
}

tasks.check {
    dependsOn(tasks.ktfmtCheck)
}
