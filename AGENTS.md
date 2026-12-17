# hireline

@[workflow](docs/workflow.md)
@[conventions](docs/conventions.md)
@[architecture](docs/architecture.md)
@[shapes](docs/shapes.md)

Before writing or changing specs or tests, read docs/testing.md
Recipes for recurring tasks live in `.claude/skills/` (also exposed via `.agents/skills/`): [`vertical-slice`](.claude/skills/vertical-slice/SKILL.md), [`add-aggregate`](.claude/skills/add-aggregate/SKILL.md), [`add-usecase`](.claude/skills/add-usecase/SKILL.md), [`write-tests`](.claude/skills/write-tests/SKILL.md), and [`code-review`](.claude/skills/code-review/SKILL.md).

## Stack
- Kotlin on JDK 25 (Temurin), Gradle with Kotlin DSL and the wrapper
- Javalin (HTTP), Flyway (migrations), PostgreSQL 18 + pgvector
- jOOQ for database access, with classes generated from the migrations
- kotlinx.serialization for JSON, wired into Javalin through its JsonMapper
- JUnit + Testcontainers + ArchUnit for tests
- The LLM is called over plain HTTP, with no client library
- Versions: `gradle/libs.versions.toml`, `.sdkmanrc`, `compose.yaml`, `.github/workflows/ci.yml`
- JDK version: change `.sdkmanrc` and `.github/workflows/ci.yml` together
- pgvector image tag: change `gradle/libs.versions.toml` and `compose.yaml` together

## Package layout (`src/main/kotlin/hireline`)
- `Main.kt` and `HirelineApp.kt`: minimal `main()` entrypoint and the composition root
- `core/<component>/{domain,app,infrastructure}`: one package per component, created when its first code lands (`chat`, `postings`)
- `core/sharedkernel`: base domain error types (`DomainError`, `NotFoundError`) and typed `Id`
- `platform`: reusable technical capabilities (`bus/`, `errors/`, `upstream/`, `time/`, `llm/`, `embeddings/`), with framework-free contracts at depth-1 (`platform/errors` holds `UpstreamError`, `UpstreamTimeoutError`, and `UpstreamRateLimitedError` mapped by driving adapters; `platform/upstream` holds the shared retry policy and provider-error helpers used by provider clients) and concrete provider implementations in sub-packages
- `startup`: process boot wiring (env settings, DB pool, retry, migrations), used only by `HirelineApp` and test bootstrap
- `webapi`: `WebApp`, `ErrorResponder`, controllers, protocol streamers, and wire models
- Migrations: `src/main/resources/db/migration`
- Generated jOOQ classes: `src/generated/jooq` (`hireline.infrastructure.jooq.generated`). Committed, so the build needs no database. CI regenerates them and fails if they differ. Never edited by hand

## Commands
- Environment check: `./console doctor`
- Fast tests (zero Docker, target <3s): `./console test:fast`
- Full test suite (fast + slow Postgres/API tests): `./console test`
- Full verification (`build` + `ktfmtCheck` + jOOQ drift check): `./console verify`
- Format Kotlin: `./console format`
- Regenerate jOOQ classes after a migration: `./console jooq`
- Local Postgres: `./console db:up`
- Local env: `cp .env.example .env` (`.env` is gitignored; only `.env.example` is committed)
- Run: `./gradlew run` (the app reads `.env` via dotenv-java; variables already set in the shell win)
- Health: `curl localhost:7070/health`
