# hireline

@[workflow](docs/workflow.md)
@[conventions](docs/conventions.md)
@[architecture](docs/architecture.md)
@[shapes](docs/shapes.md)

Before writing or changing specs or tests, read docs/testing.md

## Package map (`src/main/kotlin/hireline`)
- `Main.kt` / `HirelineApp.kt`: entrypoint and explicit composition root (`wireBus`)
- `core/<component>/{domain,app,infrastructure}`: hexagonal business components; `core/sharedkernel` holds `Id`, `DomainError`, `NotFoundError`
- `platform/<capability>/`: reusable technical contracts at depth-1, concrete providers in sub-packages (plain `java.net.http` for LLM/external HTTP — no LLM SDK)
- `startup/`: env settings, DB pool, retry, Flyway migrations (`src/main/resources/db/migration`)
- `http/`: thin HTTP/SSE driving adapter; the root holds only `HttpApi`, the rest is grouped by concern (`controllers`, `requests`, `streaming`, `errors`, `json`)
- `src/eval/kotlin/hireline/evals/` (outside `src/main`): programs that score quality, not pass/fail tests and not shipped with the app; `search/Main.kt` scores the posting search against `evals/search-questions.json`

## Key commands
- `./console test:fast` — fast tests (no Docker, target <3s)
- `./console verify` — full build, `ktfmtCheck`, fast + slow tests, and jOOQ drift check
- `./console eval:search` — score the search after changing embeddings, chunking or search limits (needs database and embeddings; not part of `verify`)
- `./console format` — format Kotlin with ktfmt
- `./console jooq` — regenerate committed `src/generated/jooq` after a migration (never edit generated files by hand)
- `./console help` — list all local commands (`doctor`, `test`, `db:up`)
