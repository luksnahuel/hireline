# Code shapes

Cross-cutting shapes used across the codebase. Report any deviation with its reason.

## Names
| Concept | Pattern | Example |
|---|---|---|
| Aggregate | singular noun | `Conversation` |
| Typed id | `<Aggregate>Id` | `ConversationId` |
| Repository port / adapters | plural noun / `Jooq<Plural>` / `Memory<Plural>` | `Conversations`, `JooqConversations`, `MemoryConversations` |
| Port to another component / its adapter | what it gives / where the data comes from | `PostingSearch`, `StoredPostingSearch` |
| Contract test | `<Plural>ContractTest` | `ConversationsContractTest` |
| Fixture builder / examples | `<Aggregate>Builder` / `<Aggregate>Examples` | `ConversationBuilder`, `ConversationExamples` |
| Enum | plural noun | `Roles` |
| Use case | `VerbNoun` | `StartConversation`, `GetConversation` |
| Hand-written test double | `Fake*` | `FakeChatClient`, `FakeLlmProvider` |

## Layout & stepdown order
- One main type per file, named after it. Nest a type only when exclusive to the parent (`Handler`, `Snapshot`).
- Keep wire-only models in `http/` beside the concern they serve (`requests/`, `streaming/`, `errors/`) and return DTOs/streams in `app/<area>/models/`.
- Inside every class: public API at top, private helpers below in stepdown reading order, `private val log` at the bottom of the class body, and class-owned constants in `companion object` at the bottom.

## Time & `toString()`
- Read time via `Clock.now()` (`platform/time/Clock.kt`); tests freeze with `Clock.stoppedAt(...)` and restore `Clock.live()` in `@AfterEach`. The domain sets timestamps (`createdAt`, `updatedAt`) — never treat a DB column default as the source of truth.
- Write a custom `toString()` only where log context or redaction needs it: ids, kinds, and sizes — never free-text bodies, keys, or secrets.
