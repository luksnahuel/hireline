# Code shapes

What each kind of code looks like. A new piece copies the shape of its kind. When it can't, the session's report says why.

## Names
| What | Name | Example |
|---|---|---|
| Aggregate | singular noun | `Conversation` |
| Typed id | `<Aggregate>Id` | `ConversationId` |
| Repository contract | plural noun | `Conversations` |
| jOOQ repository | `Jooq<Plural>` | `JooqConversations` |
| Enum | plural noun | `Roles` |
| Error | ends in `Error` | `ConversationNotFoundError` |
| Use case | verb + noun | `StartConversation`, `GetConversation` |
| DTO | `<Name>Dto` | `MessageDto` |
| Controller | `<Resource>Controller` | `ConversationsController` |
| Hand-written test double | `Fake<Name>` | `FakeLlmProvider` |

- One main type per file, and the file takes its name. A type that only makes sense inside another, like a use case's `Handler` or an aggregate's `Snapshot`, is nested in it.
- Inside a component, `domain` and `app` split by area: one aggregate and what works on it (`domain/conversations`, `app/messages`).

## Use cases
- One file per use case, named after it, in `app/<area>/`.
- The request comes first: a data class, or a data object when it has no fields, that implements `Command<R>` or `Query<R>`. Its fields are primitives.
- Its `Handler` is nested in it and implements `CommandHandler` or `QueryHandler`. It turns the primitives into value objects, works through factories and repositories, and returns `Unit`, `CreatedDto` when it creates something, a DTO, or a stream the caller reads and closes.
- A query that only reads keeps its request and its DTO in `app`. Its handler is `<Query>Handler` in `infrastructure`, and goes from jOOQ straight to the DTO.
- DTOs live in `app/<area>/models/`, one per file. They carry primitives and are `@Serializable`: they're what goes on the wire. A DTO built from an aggregate has a `from(aggregate)` factory.
- `Main.kt` registers each handler, one line per handler.

## Aggregates
- In `domain/<area>/`, next to its typed id, its repository contract and its errors.
- The constructor is private. Factories say what happened, like `Conversation.start(clock)` or `Message.fromUser(...)`, and set the typed id and `createdAt`.
- A rule is checked where the state is created or changes. A broken rule throws a named domain error.
- The persisted state is a nested `Snapshot` data class: `snapshot()` gives it, and `from(snapshot)` rebuilds the aggregate.
- An aggregate points to another by typed id, never by object.

## Repositories
- The contract is a plural noun in the domain. `add` inserts once, `findBy(id)` returns null when there's no row, and `get(id)` is a default method that throws the aggregate's not-found error.
- The jOOQ implementation lives in `infrastructure`. It maps snapshots to rows and back. A read is one query.
- What's written isn't written again: no method saves a whole aggregate graph to catch the one new row.

## Controllers
- One class per resource in `webapi`, built with what it needs and registered in `WebApp.kt` through its `registerRoutes`.
- A route reads the request, sends one command or query, and writes the result. No business logic.
- It writes the app's DTOs as they are. A model of its own exists only where the wire differs from the DTO: a request body, an SSE event.

## Time
- Time is read through the `java.time.Clock` that `Main.kt` passes in, never through a `now()` without it, so tests can stop it.
- The domain sets `createdAt`. A column default is never the source of truth.

## Logging
- The bus logs one line per request: what it was, how long it took, and whether it failed.
- Requests and aggregates write their own `toString()`, and that's what the log shows: ids, kinds and sizes. Never a message's text, a key or a secret: the text's length, not the text.
