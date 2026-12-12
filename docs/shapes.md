# Code shapes

Cross-cutting shapes used across the codebase. When a change can't follow them, the session's report says why.

## Names
| What | Name | Example |
|---|---|---|
| Aggregate | singular noun | `Conversation` |
| Typed id | `<Aggregate>Id` | `ConversationId` |
| Repository contract | plural noun | `Conversations` |
| jOOQ repository | `Jooq<Plural>` | `JooqConversations` |
| Enum | plural noun | `Roles` |
| Error | `*Error` | `ConversationNotFoundError` |
| Use case | `VerbNoun` | `StartConversation`, `GetConversation` |
| DTO | `*Dto` | `MessageDto` |
| Controller | `*Controller` | `ConversationsController` |
| Settings | `*Settings` | `LlmSettings` |
| Hand-written test double | `Fake*` | `FakeLlmProvider` |

## Files and layout
- One main type per file, named after it. Nest a type only when it belongs exclusively to the parent (`Handler`, `Snapshot`).
- Inside a component: `domain/<area>/`, `app/<area>/` (command/query return models — DTOs and stream wrappers like `AnswerStream` — in `app/<area>/models/`), `infrastructure/{repositories,queries,<port>}/`.
- In `webapi/`: controllers at the root; wire request and event models in `webapi/models/`.
- **Stepdown rule:** public API at the top; private helpers and constants at the bottom. Inside a class, private helper methods live at the bottom of the class body (stepdown order), `private val log` lives at the bottom of the class body, and class-owned constants live in the class's `companion object` at the bottom — never as top-level `private` declarations outside the class. Top-level `private` helpers, constants, and loggers are only for files with no class (such as `Main.kt`, `WebApp.kt`, or `Retry.kt`).

## Time
- Read time through static `Clock.now()` (`platform/time/Clock.kt`), which returns `Instant`.
- Tests freeze time with `Clock.stoppedAt(instant)` and restore it with `Clock.live()`.
- The domain sets `createdAt`; a column default is never the source of truth.

## Settings
- Env-var loading lives in `startup/` (`Settings.fromEnv()` and process-boot settings like `DatabaseSettings`, `HttpSettings`).
- Capability config objects (such as `LlmSettings`) stay as plain value classes in their capability sub-package under `platform/`, with no dependency on `startup/`.
- Write a custom `toString()` that redacts secrets (keys, passwords, credentials).

## Logging and `toString()`
- The bus logs one line per request: the request, elapsed ms, and failure class when it fails.
- Write a custom `toString()` only where log context or redaction needs it: ids, kinds, and sizes — never message text, keys, or secrets.

## Recipes
- `add-aggregate` (`.claude/skills/add-aggregate/`): creating or evolving aggregates, typed ids, enums, domain errors, repositories, and migrations.
- `add-usecase` (`.claude/skills/add-usecase/`): creating or evolving commands, queries, DTOs, pure-read query handlers, wiring, and controller routes.
