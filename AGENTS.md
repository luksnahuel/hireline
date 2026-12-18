# hireline

@[workflow](docs/workflow.md)
@[conventions](docs/conventions.md)
@[architecture](docs/architecture.md)
@[shapes](docs/shapes.md)

Before writing or changing specs or tests, read docs/testing.md
Recipes for recurring tasks live in `.claude/skills/` (also exposed via `.agents/skills/`): [`vertical-slice`](.claude/skills/vertical-slice/SKILL.md), [`add-aggregate`](.claude/skills/add-aggregate/SKILL.md), [`add-usecase`](.claude/skills/add-usecase/SKILL.md), [`write-tests`](.claude/skills/write-tests/SKILL.md), and [`code-review`](.claude/skills/code-review/SKILL.md).

## Package map (`src/main/kotlin/hireline`)
- `Main.kt` / `HirelineApp.kt`: entrypoint and explicit composition root (`wireBus`)
- `core/<component>/{domain,app,infrastructure}`: hexagonal business components; `core/sharedkernel` holds `Id`, `DomainError`, `NotFoundError`
- `platform/<capability>/`: reusable technical contracts at depth-1, concrete providers in sub-packages (plain `java.net.http` for LLM/external HTTP — no LLM SDK)
- `startup/`: env settings, DB pool, retry, Flyway migrations (`src/main/resources/db/migration`)
- `webapi/`: thin HTTP/SSE driving adapter (`WebApp`, `ErrorResponder`, `*Controller`)

## Key commands
- `./console test:fast` — fast tests (no Docker, target <3s)
- `./console verify` — full build, `ktfmtCheck`, fast + slow tests, and jOOQ drift check
- `./console format` — format Kotlin with ktfmt
- `./console jooq` — regenerate committed `src/generated/jooq` after a migration (never edit generated files by hand)
- `./console help` — list all local commands (`doctor`, `test`, `db:up`)
