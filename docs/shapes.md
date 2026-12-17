# Code shapes

Cross-cutting shapes used across the codebase. When a change can't follow them, the session's report says why.

## Names
| What | Name | Example |
|---|---|---|
| Aggregate | singular noun | `Conversation` |
| Typed id | `<Aggregate>Id` | `ConversationId` |
| Repository contract | plural noun | `Conversations` |
| jOOQ repository | `Jooq<Plural>` | `JooqConversations` |
| In-memory repository | `Memory<Plural>` | `MemoryConversations` |
| Repository contract test | `<Plural>ContractTest` | `ConversationsContractTest` |
| Test fixture builder | `<Aggregate>Builder` | `ConversationBuilder` |
| Realistic test examples | `<Aggregate>Examples` | `ConversationExamples` |
| Cyclic test example generator | `TestExamples` | `MessageExamples.userPrompts` |
| Repository provider (tests) | `RepositoryProvider` | `MemoryRepositoryProvider`, `JooqRepositoryProvider` |
| Scenario DSL scope marker | `@ScenarioDsl` | `PersistentBuilder` |
| Enum | plural noun | `Roles` |
| Error | `*Error` | `ConversationNotFoundError` |
| Use case | `VerbNoun` | `StartConversation`, `GetConversation` |
| DTO | `*Dto` | `MessageDto` |
| Controller | `*Controller` | `ConversationsController` |
| HTTP server wrapper | `WebApp` | `WebApp` |
| HTTP/stream error translator | `ErrorResponder` | `ErrorResponder` |
| Settings | `*Settings` | `LlmSettings` |
| Hand-written test double | `Fake*` | `FakeChatClient`, `FakeLlmProvider` |

## Files and layout
- One main type per file, named after it. Nest a type only when it belongs exclusively to the parent (`Handler`, `Snapshot`).
- Inside a component: `domain/<area>/`, `app/<area>/` (command/query return models — DTOs and stream wrappers like `AnswerStream` — in `app/<area>/models/`), `infrastructure/{repositories,queries,<port>}/`.
- In `webapi/`: `WebApp`, `ErrorResponder`, protocol streamers, and controllers at the root; wire request, error, and event models in `webapi/models/`.
- In tests: `src/test/kotlin/hireline/testsupport/` mirrors `src/main` across four sub-packages — `fixtures/` (`@ScenarioDsl`, `PersistentBuilder`, `TestExamples`, `RepositoryProvider`, `MemoryRepositoryProvider`, `JooqRepositoryProvider`, minimal `ScenarioBuilder`), `core/<component>/<area>/` (`<Aggregate>Builder` with top-level `fun <aggregate>` and `fun ScenarioBuilder.<aggregate>` DSL entrypoints, `<Aggregate>Examples`, `Memory<Plural>`), `platform/<capability>/` (`Fake*` doubles), and `testing/` (`TestPostgres`, `DbTestExtension`, `DbTest`, `ApiTest`, `HirelineApi`, `LogCapture`). Repository contract tests and implementations live in `core/<component>/infrastructure/repositories/`.
- **Strict OO and stepdown rule:** only `Main.kt` has top-level `fun main()`. Every other production file defines a class (zero procedural `*Kt` file-facade classes, enforced by `ArchitectureTest`). Inside a class, public API stays at the top, private helpers follow in stepdown order, `private val log` sits at the bottom of the class body, and class-owned constants live in the class's `companion object` at the bottom — never as top-level `private` declarations outside the class.

## Time
- Read time through static `Clock.now()` (`platform/time/Clock.kt`), which returns `Instant`. Direct wall-clock calls in `core` are forbidden (`ArchitectureTest`).
- Tests freeze time with `Clock.stoppedAt(instant)` and restore it with `Clock.live()`.
- The domain sets `createdAt`; a column default is never the source of truth.

## Settings
- Env-var loading lives in `startup/` (`Settings.fromEnv()`, `Env`, and process-boot settings like `DatabaseSettings`, `HttpSettings`).
- Capability config objects (such as `LlmSettings`) stay as plain value classes in their capability sub-package under `platform/`, with no dependency on `startup/`.
- Write a custom `toString()` that redacts secrets (keys, passwords, credentials).

## Logging and `toString()`
- The bus logs one line per request: the request, elapsed ms, and failure class when it fails.
- Write a custom `toString()` only where log context or redaction needs it: ids, kinds, and sizes — never message text, keys, or secrets.

## Recipes
- [`vertical-slice`](../.claude/skills/vertical-slice/SKILL.md): delivering a feature end-to-end outside-in — from ephemeral spec and caller contracts to minimal domain/repository APIs, adapters, tests, and self-audit.
- [`add-aggregate`](../.claude/skills/add-aggregate/SKILL.md): creating or evolving aggregates, typed ids, enums, domain errors, repositories, contract tests, builders, and migrations.
- [`add-usecase`](../.claude/skills/add-usecase/SKILL.md): creating or evolving commands, queries, DTOs, pure-read query handlers, wiring, controller routes, and tests.
- [`write-tests`](../.claude/skills/write-tests/SKILL.md): choosing the right test pyramid layer, building fixtures with `ScenarioBuilder`, writing contract/DB/API tests, and using classicist fakes.
- [`code-review`](../.claude/skills/code-review/SKILL.md): senior software craftsmanship self-audit focusing on domain modeling, cohesion, persistence safety, and test trustworthiness.
