---
name: add-aggregate
description: Creates or evolves a domain aggregate, typed id, domain error, enum, repository contract, jOOQ and in-memory repositories, shared contract tests, test builders, or Flyway migration (including running jOOQ generation). Use when adding or modifying persistent domain entities, invariants, database tables, or repository implementations.
---

# Add or evolve an aggregate

## Read first
Before writing code, check `docs/architecture.md`, `docs/conventions.md`, `docs/shapes.md`, and `docs/testing.md`. Follow their rules without duplicating them here.

## Files
| What | Location |
|---|---|
| Aggregate, typed id, enum, domain errors, repository interface | `src/main/kotlin/<root>/core/<component>/domain/<area>/` |
| jOOQ repository implementation | `src/main/kotlin/<root>/core/<component>/infrastructure/repositories/` |
| Flyway migration | `src/main/resources/db/migration/V<n>__<description>.sql` |
| Sociable domain tests | `src/test/kotlin/<root>/core/<component>/domain/<area>/` |
| `Memory<Plural>`, `<Aggregate>Examples`, `<Aggregate>Builder` (with DSL entrypoints) | `src/test/kotlin/<root>/testsupport/core/<component>/<area>/` |
| `RepositoryProvider`, `MemoryRepositoryProvider`, `JooqRepositoryProvider` wiring | `src/test/kotlin/<root>/testsupport/fixtures/` |
| `<Plural>ContractTest`, `Memory<Plural>Test`, `Jooq<Plural>Test` | `src/test/kotlin/<root>/core/<component>/infrastructure/repositories/` |

## Typed id
- Extend the shared-kernel `Id` with only the constructors real production code calls: typically `()` (for creation) and `(value: UUID)` (for persistence reconstitution); add `(raw: String)` only when an application command or query parses an external string id at the bus boundary.
- No companion object; `Id` handles UUID v7 generation, parsing, `InvalidIdError`, equality, and `toString()`.
- Skeleton (showing all three constructors when external string ids cross the bus): [examples/NoteId.kt](examples/NoteId.kt).

## Aggregate
- Keep the primary constructor `private`.
- Expose intent-revealing factories in `companion object` that assign `<Aggregate>Id()` and `Clock.now()`.
- Validate invariants at creation and mutation; throw named `DomainError` subclasses (never `require`, `check`, or `error()`).
- Reference other aggregates by typed id only, never by object reference.
- Implement `equals` and `hashCode` by `id` (same concrete class and equal `id`).
- Persist state through a nested `data class Snapshot`, a `snapshot()` method, and `companion object { fun from(snapshot: Snapshot) }`.
- Write a custom `toString()` only when log context or redaction requires it (ids, kinds, sizes — never body text or secrets).
- Keep all private helpers inside the class body (stepdown order) and constants in its `companion object` — zero top-level procedural helper files.
- Skeleton: [examples/Note.kt](examples/Note.kt).

## Repository
- Name the domain interface as a plural noun (`Notes`).
- Declare only the methods a real production command or query actually invokes (e.g., `add` or `save`, and `findBy`/`get` only when a production caller looks up by id). Never add speculative CRUD methods or test-only inspection hooks to the production interface — put test-only inspection helpers on `Memory<Plural>` or query the database directly in `Jooq<Plural>Test`.
- Skeleton (illustrative when a caller looks up by id): [examples/Notes.kt](examples/Notes.kt).
- Implement `Jooq<Plural>` in `infrastructure/repositories/`:
  - Map snapshots to table rows and records back via `<Aggregate>.from(...)`.
  - Convert `Instant` <-> `OffsetDateTime` in UTC (`atOffset(ZoneOffset.UTC)` / `toInstant()`).
  - Map enums with an exhaustive `when` in both directions; throw `IllegalStateException` on an unknown database value.
  - Catch `DataAccessException` on Postgres foreign-key violation (`23503`) matching the exact FK constraint name on `PSQLException`, and throw the referenced `<Aggregate>NotFoundError`.
  - Keep private mapping helpers inside the repository class body (stepdown order) and SQL constants in its `companion object`.
- Skeleton: [examples/JooqNotes.kt](examples/JooqNotes.kt).

## Test doubles, builders, and contract tests
- Implement `Memory<Plural>` in `testsupport/core/<component>/<area>/` storing `Snapshot` records and rebuilding fresh aggregates via `<Aggregate>.from(snapshot)` on every read. Honor ordering, `NotFoundError`, and any named repository-contract uniqueness `DomainError`; keep DB-only schema checks (FKs, cascades, column types/dimensions) in `Jooq<Plural>Test`. Expose the repository on `RepositoryProvider`, `MemoryRepositoryProvider`, and `JooqRepositoryProvider` in `testsupport/fixtures/`.
  - Skeleton: [examples/MemoryNotes.kt](examples/MemoryNotes.kt).
- Add `<Aggregate>Examples` in `testsupport/core/<component>/<area>/` combining realistic named constants (for assertions) with `TestExamples` rotating generators (for varied builder defaults).
  - Skeleton: [examples/NoteExamples.kt](examples/NoteExamples.kt).
- Add `<Aggregate>Builder(repositories: RepositoryProvider? = null)` extending `@ScenarioDsl`-annotated `PersistentBuilder<T>` in `testsupport/core/<component>/<area>/`:
  - Keep all fields `private var` and expose fluent `apply` methods returning `this`.
  - Override `doBuild()` and `doSave(value)` (`repositories?.<plural>?.add(value)`), and pass `repositories` directly into `child(...)` builders (zero persist lambdas).
  - Place both unsaved (`fun <aggregate>(...)`) and persisted (`fun ScenarioBuilder.<aggregate>(...)`) DSL entrypoints in the same file so `ScenarioBuilder` stays minimal.
  - Skeleton: [examples/NoteBuilder.kt](examples/NoteBuilder.kt).
- Write an abstract `<Plural>ContractTest` covering every operation on the repository contract (writes, lookups, `<Aggregate>NotFoundError` when `get` exists, named uniqueness `DomainError`s, full-snapshot updates, nullable/empty round-trips, ordering/mutations, and snapshot isolation), then extend it with `Memory<Plural>Test` (fast) and `Jooq<Plural>Test` (`@Tag("slow")`, rollback `DbTestExtension`, plus Postgres FK `23503`, cascade, sequence-ordering, and column-type/dimension tests).
  - Skeletons: [examples/NotesContractTest.kt](examples/NotesContractTest.kt), [examples/JooqNotesTest.kt](examples/JooqNotesTest.kt).

## Migrations and jOOQ
- Add a new Flyway migration `V<n>__<description>.sql`; never edit an applied migration.
- When insertion ordering is required, use `BIGINT GENERATED ALWAYS AS IDENTITY` (never `max(position) + 1`).
- Stop and ask before adding indexes.
- Run `./console jooq` after any migration change. Never edit generated jOOQ classes by hand.

## Tests
- Write sociable domain tests for invariants, equality, and clock-driven creation in `src/test/.../domain/<area>/`.
- Use `@ParameterizedTest` with `Named.of(...)` for input variants, place `@Test` methods at the top of the file, and restore `Clock.live()` in `@AfterEach` whenever a test stops the clock.
- Run `./console test:fast` during development and `./console verify` when done.

## Done when
*(Mechanical checks — layer imports, aggregate constructors/equals/hashCode, zero `require`/`check` in domain, zero direct wall-clock calls, zero `*Kt` facades, formatting, and jOOQ drift — are verified by `ArchitectureTest`, `ktfmt`, and `./console verify`.)*
- [ ] Other aggregates are referenced only by typed id, and invariants express domain concepts cleanly.
- [ ] Enum database conversions use exhaustive `when`, and FK handling checks the exact migration constraint name.
- [ ] Insertion ordering uses an identity column (never `max(...) + 1`), and no unrequested indexes were added.
- [ ] Custom `toString()` is added only where needed and never exposes body text or secrets.
- [ ] `Memory<Plural>`, `RepositoryProvider` wiring, `<Aggregate>Examples`, `@ScenarioDsl` fluent `<Aggregate>Builder` (with `ScenarioBuilder` extensions), `<Plural>ContractTest`, `Memory<Plural>Test`, and `Jooq<Plural>Test` (including Postgres FK checks) all pass.
