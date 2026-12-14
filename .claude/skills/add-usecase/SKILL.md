---
name: add-usecase
description: Creates or changes a command, query, DTO, pure-read query handler, bus registration, HTTP controller route, or use-case tests. Use when adding or modifying application use cases, read projections, request/response models, or webapi endpoints.
---

# Add or change a use case

## Read first
Before writing code, check `docs/architecture.md`, `docs/conventions.md`, `docs/shapes.md`, `docs/testing.md`, and the ephemeral spec gate in `docs/workflow.md`. Follow their rules without duplicating them here.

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
| Handler and controller wiring | `src/main/kotlin/<root>/<App>App.kt`, `src/main/kotlin/<root>/webapi/WebApp.kt` |
| Fast sociable use-case tests | `src/test/kotlin/<root>/core/<component>/app/<area>/` |
| Pure-read DB query tests | `src/test/kotlin/<root>/core/<component>/infrastructure/queries/` |
| Thin HTTP API tests | `src/test/kotlin/<root>/webapi/` |

## Request
- Write the request as a `data class` (or `data object` when it has no fields) implementing `Command<R>` or `Query<R>`.
- Carry primitive fields only — domain types never cross the bus (enforced by `ArchitectureTest`).
- Write a custom `toString()` when log context or redaction is needed (ids, kinds, sizes — never free-text bodies or secrets).

## Command handler
- Nest `class Handler` inside the command implementing `CommandHandler<C, R>`.
- Convert primitives into typed ids and value objects, then orchestrate through domain factories, repositories, and depth-1 platform contracts.
- **Existence checks:** never load a referenced parent aggregate solely to check existence on an insert — let the database foreign key fail in the repository and map to `<Parent>NotFoundError`.
- **Exception for conditional non-writing commands:** when a command reads an existing child collection first and an empty result is ambiguous between "empty parent" and "missing parent" (for example, archiving or replacing the latest note in a notebook), call `parents.get(parentId)` only on the empty-collection branch so a missing parent throws `<Parent>NotFoundError` (404) while an existing empty parent throws the specific `DomainError` (400).
- Extract translation or prompt/payload assembly into a focused `internal class` in `app/<area>/` rather than top-level functions or sprawling handler methods.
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
- Keep controllers thin and declarative: route registration, `Accept` header check (for streaming routes, throwing `NotAcceptableError`), JSON request parsing (catching `SerializationException` and throwing `InvalidBodyError`), single `Bus` dispatch, and delegation to protocol streamers or JSON responses.
- For bodyless `POST` commands (such as `POST /notebooks` or `POST /notebooks/{id}/archive`), dispatch directly using a `data object` or path-parameter command without parsing a body.
- Keep private parsers inside the controller class body (stepdown order) and constants in its `companion object`. Delegate streaming or protocol concurrency to a dedicated class in `webapi/`.
- Skeleton: [examples/NotesController.kt](examples/NotesController.kt).
- Register every handler explicitly with `bus.register(...)` in `<App>App.wireBus(...)` (verified by `WiringTest`) and every controller in `WebApp`.

## Tests
- Start with the ephemeral spec gate (`docs/workflow.md`), then implement approved scenarios directly as JUnit tests at the proper pyramid layer (never commit `.feature` files):
  - **Command use cases:** fast sociable tests on `Memory*` repositories + `ScenarioBuilder` + `Fake*` collaborators ([examples/CreateNoteTest.kt](examples/CreateNoteTest.kt)).
  - **Pure-read queries:** rollback `DbTest` verifying empty results, ordering, exact DTO fields, missing-row `NotFoundError`, and malformed id `InvalidIdError` ([examples/GetNoteHandlerTest.kt](examples/GetNoteHandlerTest.kt)).
  - **Thin API tests:** add 1 happy-path test per endpoint in `*ApiTest` (setting up state via `ScenarioBuilder`, never over HTTP), plus controller-only HTTP/SSE protocol checks if the route introduces new status codes, headers, or streaming semantics.

## Done when
*(Mechanical checks — layer imports, Bus boundary, complete `Bus` wiring, zero `*Kt` facades, formatting, and jOOQ drift — are verified by `ArchitectureTest`, `WiringTest`, `ktfmt`, and `./console verify`.)*
- [ ] Command handlers avoid unnecessary existence queries on inserts (and use the empty-branch parent lookup only when empty vs. missing is genuinely ambiguous).
- [ ] Pure-read queries map jOOQ results directly to DTOs without loading domain aggregates.
- [ ] Requests carry only primitives, and `toString()` redacts free-text or sensitive fields when logged.
- [ ] Controllers stay thin (no business logic or inline streaming concurrency) and keep wire-only models in `webapi/models/`.
- [ ] Fast use-case tests (or `DbTest` for queries) and a thin `ApiTest` happy path cover every approved scenario, and `./console verify` passes.
