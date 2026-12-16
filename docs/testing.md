# Testing

## What a test targets
A test targets a unit of behavior, not a unit of code such as a class or a function. A refactor that keeps the behavior doesn't break a test. Tests are code too: each one adds coupling, so each one earns its place.

## Test pyramid
Run fast tests (`./console test:fast`, zero Docker, target <3s) during development and full verification (`./console verify`) before finishing. Any test that starts Docker or Postgres carries `@Tag("slow")`.

| Level | Speed | Infrastructure | What it covers |
|---|---|---|---|
| Domain tests | fast | Plain JUnit | Aggregate invariants, typed ids, equality, clock-driven creation |
| Sociable use-case tests | fast | `MemoryRepositoryProvider` + `ScenarioBuilder` + `Fake*` | Every business rule, command orchestration, prompt assembly, validation, and failure/cancellation recovery |
| Platform & startup tests | fast | Plain JUnit / in-process fake server | Retry policies, error classification, parsers, `Bus`, DB retry, HTTP client transport (`FakeLlmProvider`) |
| Repository contract tests | fast + slow | Abstract `*ContractTest` extended by `Memory*Test` (fast) and `Jooq*Test` (`DbTestExtension`, slow) | Liskov Substitution between `Memory*` and `Jooq*` (`add`, `findBy`, `get`, ordering, `replace`, `NotFoundError`, named uniqueness `DomainError`s, snapshot isolation); `Jooq*Test` adds DB-only schema checks (FKs, cascades, sequences, column types/dimensions) |
| DB query tests | slow (`DbTest`) | Per-test rollback transaction (`autoCommit = false` + savepoint support) against singleton `TestPostgres` | Pure-read query handlers (`Get*Handler`): ordering, missing rows, malformed ids, exact DTO fields |
| Thin API tests | slow (`ApiTest`) | Shared `HirelineApp` + real `HikariDataSource` + real commits + table truncation + `ScenarioBuilder` | 1 happy path per endpoint plus controller-only HTTP/SSE protocol behavior (`Accept`/406, malformed JSON/400, `DomainError` 400/404 payloads, `UpstreamError` 502/503/504 redaction, SSE `error` events, client disconnect) |
| Architecture, wiring & harness tests | fast | ArchUnit + JUnit | Layer dependencies, DDD/OO invariants, every `Command`/`Query` wired on `Bus`, doc links and skill portability |

## Modular `testsupport` layout
`src/test/kotlin/hireline/testsupport/` mirrors `src/main`:
- `fixtures/`: `@ScenarioDsl`, `PersistentBuilder`, `TestExamples`, `RepositoryProvider`, `MemoryRepositoryProvider`, `JooqRepositoryProvider`, and minimal `ScenarioBuilder(val repositories: RepositoryProvider)`.
- `core/<component>/<area>/`: `<Aggregate>Builder` (with `fun <aggregate>(...)` and `fun ScenarioBuilder.<aggregate>(...)` DSL entrypoints), `<Aggregate>Examples`, and `Memory<Plural>`.
- `platform/<capability>/`: `Fake*` capability test doubles (`FakeChatClient`, `FakeLlmProvider`).
- `testing/`: `TestPostgres`, `DbTestExtension`, `DbTest`, `ApiTest`, `HirelineApi`, and `LogCapture`.

## Fixtures and `Memory*` repositories
- Share `@ScenarioDsl`-annotated `PersistentBuilder`, `RepositoryProvider`, `<Aggregate>Builder`, `<Aggregate>Examples`, and `ScenarioBuilder` across fast use-case tests (`MemoryRepositoryProvider`), `DbTest` (`JooqRepositoryProvider`), and `ApiTest` (`JooqRepositoryProvider`). Never set up test state over HTTP when `ScenarioBuilder` can persist it directly.
- Keep `ScenarioBuilder` minimal with zero aggregate-specific methods; each aggregate defines its unsaved (`fun <aggregate>`) and persisted (`fun ScenarioBuilder.<aggregate>`) DSL entrypoints alongside `<Aggregate>Builder`.
- Keep builder state `private var` with fluent `apply` setters returning `this`, override `doBuild()` and `doSave(value)`, and pass `repositories` into `child(...)` builders so parents always persist before children without persist lambdas.
- Use concrete, realistic domain examples in `*Examples` — combining named assertion constants with `TestExamples` cyclic generators for varied builder defaults, never generic placeholders like `"foo"`, `"Old answer"`, or `"New answer"`.
- `Memory*` repositories store snapshots and reconstruct fresh aggregates via `from(snapshot)` on every read, honor exact ordering, `NotFoundError`, and any named uniqueness `DomainError` that is part of the repository contract (proving parity in `*ContractTest`), and do **not** simulate DB-only schema checks (FKs, cascades, column types/dimensions — those belong in `Jooq*Test`).

## Fakes
- Prefer hand-written in-memory fakes over mocking frameworks.
- Drive multi-step behavior (retries, retry exhaustion, non-retryable fail-fast, mid-stream drops) with **staged response sequences** — never assert call counts on fakes.
- Assert an outbound boundary on a fake only when the outbound effect itself is the requirement: outbound prompt/request payload, zero outbound requests on rejected invalid input, or upstream stream closed on disconnect.

## Shape of a test
- Put `@Test` / `@ParameterizedTest` methods at the **top** of every test file; put `@BeforeEach`/`@AfterEach`, fields, private helpers, and `companion object` at the **bottom**.
- Each test checks one behavior, named in business terms rather than method names.
- Split Given, When, and Then by blank lines with zero comments.
- Use `@ParameterizedTest` with `Named.of(...)` for input/output variants.
- Place a new test in an existing test file when one fits; add a new file only when none does.
- Assert logs only when logging is an explicit requirement, and always via `LogCapture` (never `System.setErr` or `System.setOut`).
- **Break-the-code-once check:** before trusting a new test, confirm that breaking the production behavior it guards makes the test fail.
