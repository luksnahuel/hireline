# Testing

Tests target behavior, not implementation units: place each test at the lowest, fastest pyramid layer that proves it. Run `./console test:fast` (zero Docker, <3s) while iterating and `./console verify` before finishing.

## Test pyramid
| Level | Speed | Setup | Covers |
|---|---|---|---|
| Domain | fast | Plain JUnit | Invariants, transitions, typed ids, equality, `Clock` usage |
| Sociable use-case | fast | `MemoryRepositoryProvider` + `ScenarioBuilder` + `Fake*` | Command orchestration, business rules, validation, failure/cancellation recovery |
| Platform & startup | fast | Plain JUnit / in-process fake HTTP server | Retries, error classifiers, parsers, `Bus`, client transport |
| Repository contract | fast + slow | Abstract `*ContractTest` extended by `Memory*Test` and `Jooq*Test` (`DbTestExtension`) | Liskov parity (writes, lookups, ordering, `NotFoundError`, contract uniqueness errors, full-snapshot updates, snapshot isolation); DB-only checks (FKs, cascades, sequences, column constraints) stay in `Jooq*Test` |
| DB query | slow (`DbTest`) | Per-test rollback tx (`autoCommit = false` + savepoints) | Pure-read `Get*Handler`: filters, ordering, missing rows, malformed ids, exact DTO fields |
| Thin API | slow (`ApiTest`) | Shared `HirelineApp` + real commits + truncation + `ScenarioBuilder` | 1 happy path per endpoint + controller-only HTTP/SSE semantics (status mapping, `Accept`/406, malformed JSON/400, redaction, disconnect) |

## Fixtures, `Memory*` & fakes
- Share `@ScenarioDsl` builders, realistic `<Aggregate>Examples` (`TestExamples` cyclic defaults, never `"foo"`), and minimal `ScenarioBuilder` (aggregate DSL extensions beside `<Aggregate>Builder`) across use-case, `DbTest`, and `ApiTest`. Never set up state over HTTP when `ScenarioBuilder` works.
- `Memory*` stores `Snapshot`s and rebuilds fresh aggregates via `from(snapshot)` on every read, matching `Jooq*` ordering, `NotFoundError`, and contract uniqueness errors. Put test-only inspection on `Memory*` or query Postgres directly in `Jooq*Test` — never add test-only methods to production ports.
- Prefer hand-written classicist fakes over mocks. Drive multi-step retries/failures with staged sequences — never assert call counts; assert outbound calls only when the outbound effect itself is the requirement.

## Shape
- `@Test` / `@ParameterizedTest` at top; `@BeforeEach`/`@AfterEach`, fields, helpers, `companion object` at bottom.
- Business-term names, blank-line Given/When/Then with zero comments, `@ParameterizedTest` + `Named.of(...)` for variants, `LogCapture` for required logs, break-the-code-once check before trusting a new test.
- Never assert the wording of a prompt. Test what our code decides (what goes into the prompt, in what order, escaped how), and check what the model does by running it.
