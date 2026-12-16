---
name: write-tests
description: Guides writing fast, trustworthy tests across the hexagonal DDD test pyramid using modular testsupport packages, @ScenarioDsl fluent builders, RepositoryProvider, TestExamples, ScenarioBuilder, snapshot-honoring Memory* repositories, shared contract tests, rollback DbTest, thin real-commit ApiTest, and classicist fakes. Use when designing, adding, or refactoring tests at any layer.
---

# Write tests

## Read first
Before writing tests, read `docs/testing.md`, `docs/shapes.md`, and the ephemeral spec gate in `docs/workflow.md`. Follow their rules without duplicating them here.

## Pyramid decision table
Put every behavior at the **lowest, fastest layer** that genuinely proves it:

| Behavior under test | Layer | Infrastructure | Tag / speed |
|---|---|---|---|
| Aggregate invariants, value objects, typed ids, equality, clock usage | Domain test | Plain JUnit | fast |
| Command orchestration, business branches, validation, outbound payload assembly, failure/cancellation recovery | Sociable use-case test | `MemoryRepositoryProvider` + `ScenarioBuilder` + `Fake*` | fast |
| Retry policy, error classifier, parser, `Bus`, HTTP client transport | Platform / startup test | Plain JUnit or in-process fake HTTP server | fast |
| Repository CRUD, ordering, `NotFoundError`, named uniqueness `DomainError`s, snapshot isolation | Shared contract test | Abstract `*ContractTest` extended by `Memory*Test` and `Jooq*Test` | fast + `@Tag("slow")` |
| Postgres FK `23503` mapping, cascades, identity sequences, column types/dimensions | `Jooq*Test` | `@Tag("slow")` + `DbTestExtension` (rollback tx) | slow |
| Pure-read query handlers (`Get*Handler`) and SQL projections | DB query test | `DbTest` (`autoCommit = false` + savepoint rollback) | slow |
| Route wiring, status mapping, JSON/SSE protocol, `Accept`/406, error redaction, disconnect cancellation | Thin API test | `ApiTest` (real app, real pool, real commits, truncation + `ScenarioBuilder`) | slow |
| Layer imports, DDD/OO invariants, `Bus` handler wiring, doc/skill integrity | Harness tests | `ArchitectureTest`, `WiringTest`, `HarnessTest` | fast |

## Modular `testsupport` layout
Organize `src/test/kotlin/<root>/testsupport/` into four sub-packages mirroring `src/main`:
- `testsupport/fixtures/`: `@ScenarioDsl`, `PersistentBuilder`, `TestExamples`, `RepositoryProvider`, `MemoryRepositoryProvider`, `JooqRepositoryProvider`, and minimal `ScenarioBuilder(val repositories: RepositoryProvider)`.
- `testsupport/core/<component>/<area>/`: `<Aggregate>Builder` (plus its unsaved `fun <aggregate>` and persisted `fun ScenarioBuilder.<aggregate>` DSL entrypoints), `<Aggregate>Examples`, and `Memory<Plural>`.
- `testsupport/platform/<capability>/`: `Fake*` capability test doubles.
- `testsupport/testing/`: `TestPostgres`, `DbTestExtension`, `DbTest`, `ApiTest`, `LogCapture`, and the HTTP test client.

## Fixtures: `@ScenarioDsl`, `PersistentBuilder`, `RepositoryProvider`, and `ScenarioBuilder`
- Annotate `PersistentBuilder<T>(protected val repositories: RepositoryProvider? = null)` with `@ScenarioDsl` (`@DslMarker`) so nested child blocks get compile-time scope safety and cannot accidentally call outer parent builder methods.
- Keep builder state `private var` with fluent `apply` methods returning `this`, override `doBuild()` and `doSave(value)`, and call `child({ parent -> ChildBuilder(parent.id, repositories) }, configure)` so parent rows always persist before child rows in both `Memory*` and Postgres — with zero persist lambdas.
- Keep `ScenarioBuilder(val repositories: RepositoryProvider)` minimal with zero aggregate-specific methods; place both unsaved (`fun <aggregate>(...)`) and persisted (`fun ScenarioBuilder.<aggregate>(...)`) DSL entrypoints next to each `<Aggregate>Builder` so `ScenarioBuilder` never becomes a god class.
- Pair named domain constants in `<Aggregate>Examples` with thread-safe `TestExamples` rotating generators so builders produce varied realistic defaults without placeholders like `"foo"` or `"Old text"`.
- Share the exact same `ScenarioBuilder(repositories)` across fast use-case tests (`MemoryRepositoryProvider`), `DbTest` (`JooqRepositoryProvider`), and `ApiTest` (`JooqRepositoryProvider`). Never chain HTTP calls to set up test fixtures.
- Skeleton: [examples/ScenarioBuilder.kt](examples/ScenarioBuilder.kt).

## Snapshot-honoring `Memory*` repositories and shared contract tests
- Store `Snapshot` values inside `Memory<Plural>` and reconstruct fresh instances via `<Aggregate>.from(snapshot)` on every read, so mutating an aggregate without saving can never silently leak into storage.
- Honor exact ordering, `NotFoundError`, and any named repository-contract uniqueness `DomainError` in both `Memory*` and `Jooq*` (proving parity in `*ContractTest`); keep DB-only schema checks (FKs, cascades, column types/dimensions) exclusively in `Jooq<Plural>Test`.
- Guarantee Liskov Substitution with an abstract `<Plural>ContractTest` extended by `Memory<Plural>Test` (fast, zero Docker) and `Jooq<Plural>Test` (`@Tag("slow")`, `@RegisterExtension val db = DbTestExtension()`). Assert full `snapshot()` equality after updates (mutating every mutable field), round-trip nullable/empty optional fields, and check `assertNotSame` / mutation isolation only on mutable aggregates (not immutable values).

## Rollback `DbTest` vs. real-commit `ApiTest`
- **`DbTest` (`@Tag("slow")`):** opens a single JDBC connection with `autoCommit = false` and a savepoint-based jOOQ `TransactionProvider` against a singleton Testcontainers Postgres (migrated once), exposes `dsl`, `repositories` (`JooqRepositoryProvider`), and `scenario`, freezes `Clock`, and rolls back + restores `Clock.live()` in `@AfterEach`. Nested `dsl.transaction { ... }` calls use savepoints instead of committing early.
- **`ApiTest` (`@Tag("slow")`):** runs one shared app instance with a real `HikariDataSource` and real commits (so post-commit visibility and connection-pool behavior are never masked), truncating all non-Flyway tables and resetting fakes + `Clock` around each test. Keep `ApiTest` thin: 1 happy path per endpoint + controller-only HTTP/SSE protocol checks.
- Skeleton: [examples/NotesApiTest.kt](examples/NotesApiTest.kt).

## Classicist fakes
- Write small, explicit in-memory fakes instead of using mocking libraries.
- Verify retry, exhaustion, fail-fast, and mid-stream drop rules using **staged response sequences**:
  - Retry succeeds: stage 2 transient failures + 1 success -> assert success result.
  - Exhaustion stops retrying: stage 3 transient failures + 1 unreachable success -> assert expected error (proves it never called attempt 4 without checking call counts).
  - Non-retryable fails immediately: stage 1 permanent failure + 1 unreachable success -> assert expected error immediately.
- Never assert call counts on fakes. Inspect outbound boundaries only when the outbound effect itself is the requirement: exact outbound payload sent, zero outbound calls on rejected invalid input, or upstream stream closed on disconnect.

## Structure and verification
- Place all `@Test` / `@ParameterizedTest` methods at the **top** of every test class; place `@BeforeEach`/`@AfterEach`, fields, private helpers, and `companion object` at the **bottom**.
- Separate Given, When, and Then by single blank lines with **zero comments**.
- Use `@ParameterizedTest(name = ...)` with `Named.of(...)` for variant tables.
- Assert logs only when logging is an explicit requirement, and always via `LogCapture`, never by redirecting `System.setErr` or `System.setOut`.
- Cover every new `if (...) throw`, validation guard, or fallback branch in the diff with a behavioral test — or remove it as dead code.
- Assert typed errors and contract properties (retryability, redacted client messages) rather than fragile internal diagnostic prose.
- **Break-the-code-once check:** temporarily break the production rule your new test guards (or confirm a deliberate bug turns it red) before trusting a green run.
- Run `./console test:fast` (target <3s, zero Docker) during iteration and `./console verify` before finishing.

## Done when
- [ ] Every approved scenario lives at the lowest pyramid level that genuinely verifies it.
- [ ] Fixtures live in the modular `testsupport` layout using `@ScenarioDsl`, `RepositoryProvider`, `ScenarioBuilder` extensions, and realistic `*Examples` + `TestExamples` (never HTTP setup chains or placeholder strings).
- [ ] New repositories have snapshot-honoring `Memory*`, `RepositoryProvider` wiring, abstract `*ContractTest`, `Memory*Test`, and `Jooq*Test` (with DB-only constraint tests).
- [ ] Fakes use staged sequences with zero call-count assertions; outbound assertions test only true outbound requirements.
- [ ] Tests sit at the top of each file with blank-line Given-When-Then, zero comments, and pass `./console test:fast` and `./console verify`.
