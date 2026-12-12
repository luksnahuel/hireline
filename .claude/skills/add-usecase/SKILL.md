---
name: add-usecase
description: Creates or changes a command, query, DTO, pure-read query handler, bus registration, or HTTP controller route. Use when adding or modifying application use cases, read projections, request/response models, or webapi endpoints.
---

# Add or change a use case

## Read first
Before writing code, check `docs/architecture.md`, `docs/conventions.md`, `docs/shapes.md`, and `docs/testing.md`. Follow their rules without duplicating them here.

## Kinds
| Kind | Contract | Result (`R`) |
|---|---|---|
| Command | `Command<R>` | `Unit`, `CreatedDto`, a DTO, or a closeable stream of primitives |
| Query | `Query<R>` | A DTO or `List<DTO>` |

## Files
| What | Location |
|---|---|
| Command (with nested `Handler`) or Query | `src/main/kotlin/<root>/core/<component>/app/<area>/` |
| Return models (DTOs, stream wrappers) | `src/main/kotlin/<root>/core/<component>/app/<area>/models/` |
| Pure-read query handler | `src/main/kotlin/<root>/core/<component>/infrastructure/queries/` |
| Wire-only request or SSE event models | `src/main/kotlin/<root>/webapi/models/` |
| HTTP controller | `src/main/kotlin/<root>/webapi/` |
| Handler and controller wiring | `src/main/kotlin/<root>/Main.kt`, `src/main/kotlin/<root>/webapi/WebApp.kt` |
| End-to-end tests | `src/test/kotlin/<root>/*EndToEndTest.kt` |

## Request
- Write the request as a `data class` (or `data object` when it has no fields) implementing `Command<R>` or `Query<R>`.
- Carry primitive fields only — domain types never cross the bus.
- Write a custom `toString()` when log context or redaction is needed (ids, kinds, sizes — never free-text bodies or secrets).

## Command handler
- Nest `class Handler` inside the command implementing `CommandHandler<C, R>`.
- Convert primitives into typed ids and value objects, then orchestrate through domain factories and repositories.
- **Never load a referenced aggregate solely to check existence.** Let the database foreign key fail in the repository and map to `<Aggregate>NotFoundError`.
- Skeleton: [examples/CreateNote.kt](examples/CreateNote.kt).

## Pure-read query handler
- Keep the query class and its DTO in `app/<area>/`; place `<Query>Handler` in `infrastructure/queries/`.
- Query jOOQ straight into the DTO (using `multiset` for nested collections) without loading aggregates or repositories.
- Parse typed ids at the top of `handle`, and throw `<Aggregate>NotFoundError` when the target row is missing.
- Skeletons: [examples/GetNote.kt](examples/GetNote.kt), [examples/GetNoteHandler.kt](examples/GetNoteHandler.kt).

## DTOs
- Place `@Serializable` data classes of primitives in `app/<area>/models/`, one per file.
- Add a `companion object { fun from(aggregate) }` factory only when the DTO is built from an aggregate.

## Controller and wiring
- Keep one `<Resource>Controller` per resource in `webapi/`, exposing `registerRoutes(routes: RoutesConfig)`.
- Parse JSON request bodies with `Json.decodeFromString`, catching `SerializationException` and throwing `InvalidBodyError`.
- On streaming endpoints, check the `Accept` header for `text/event-stream` and throw `NotAcceptableError` if absent.
- Send one command or query through `Bus` and write DTOs directly; keep wire-only request and SSE event models in `webapi/models/`.
- Keep private request parsers and stream helpers inside the controller class body (stepdown order) and constants in its `companion object`.
- Skeleton: [examples/NotesController.kt](examples/NotesController.kt).
- Register every handler explicitly with `bus.register(...)` in `Main.kt` and every controller in `WebApp.kt`.

## Tests
- Add one end-to-end test per approved Gherkin scenario in the feature's `*EndToEndTest` (real HTTP and real Postgres, external edges faked).

## Done when
*(Mechanical checks — layer imports, formatting, tests, and jOOQ drift — are verified by `ArchitectureTest`, `ktfmt`, and CI.)*
- [ ] Command handlers do not load referenced aggregates solely to check existence (DB FK maps to `<Aggregate>NotFoundError`).
- [ ] Pure-read queries map jOOQ results directly to DTOs without going through domain aggregates.
- [ ] Requests hold only primitives, and `toString()` redacts free-text or sensitive fields when logged.
- [ ] Controllers hold no business logic, dispatch one request through `Bus`, and keep wire-only models in `webapi/models/`.
- [ ] New handlers are registered in `Main.kt`, controllers in `WebApp.kt`, and every approved Gherkin scenario has an end-to-end test.
