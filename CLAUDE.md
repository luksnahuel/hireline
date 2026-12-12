# hireline

@docs/workflow.md
@docs/conventions.md
@docs/architecture.md
@docs/shapes.md

Before writing or changing tests, read docs/testing.md
Recipes for recurring tasks (`add-aggregate`, `add-usecase`) live in `.claude/skills/`.

## Stack
- Kotlin on JDK 25 (Temurin), Gradle with Kotlin DSL and the wrapper
- Javalin (HTTP), Flyway (migrations), PostgreSQL 18 + pgvector
- jOOQ for database access, with classes generated from the migrations
- kotlinx.serialization for JSON, wired into Javalin through its JsonMapper
- JUnit + Testcontainers for tests
- The LLM is called over plain HTTP, with no client library
- Versions: `gradle/libs.versions.toml`, `.sdkmanrc`, `compose.yaml`, `.github/workflows/ci.yml`
- JDK version: change `.sdkmanrc` and `.github/workflows/ci.yml` together
- pgvector image tag: change `gradle/libs.versions.toml` and `compose.yaml` together

## Package layout (`src/main/kotlin/hireline`)
- `Main.kt`: `main()` and `start()`, the composition root
- `core/<component>/{domain,app,infrastructure}`: one package per component, created when its first code lands. Only `chat` has code
- `core/sharedkernel`: the base error types every component's domain extends
- `platform`: reusable technical capabilities (`bus/`, `time/`, `llm/`), with contracts at depth-1 and concrete provider implementations in sub-packages
- `startup`: process boot wiring (env settings, DB pool, retry, migrations), used only by `Main.kt` and test bootstrap
- `webapi`: Javalin app and routes
- Migrations: `src/main/resources/db/migration`
- Gherkin specs: `docs/specs`
- Generated jOOQ classes: `src/generated/jooq` (`hireline.infrastructure.jooq.generated`). Committed, so the build needs no database. CI regenerates them and fails if they differ. Never edited by hand

## Commands
- Build: `./gradlew build`
- Format: `./gradlew ktfmtFormat` (the build fails on unformatted Kotlin)
- Test: `./gradlew test` (needs Docker; on Colima, export `DOCKER_HOST=unix://$HOME/.colima/default/docker.sock` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`)
- Local Postgres: `docker compose up -d --wait`
- Local env: `cp .env.example .env` (`.env` is gitignored; only `.env.example` is committed)
- Regenerate jOOQ classes after a migration: `./gradlew generateJooq` (needs Docker: it migrates a throwaway Postgres and reads it)
- Run: `./gradlew run` (the app reads `.env` via dotenv-java; variables already set in the shell win)
- Health: `curl localhost:7070/health`
