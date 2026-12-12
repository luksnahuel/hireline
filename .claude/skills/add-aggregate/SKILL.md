---
name: add-aggregate
description: Creates or evolves a domain aggregate, typed id, domain error, enum, repository contract, jOOQ repository, or Flyway migration (including running generateJooq). Use when adding or modifying persistent domain entities, invariants, database tables, or repository implementations.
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

## Typed id
- Extend the shared-kernel `Id` with three plain constructors: `()`, `(raw: String)`, and `(value: UUID)`.
- No companion object; `Id` handles UUID v7 generation, parsing, `InvalidIdError`, equality, and `toString()`.
- Skeleton: [examples/NoteId.kt](examples/NoteId.kt).

## Aggregate
- Keep the primary constructor `private`.
- Expose intent-revealing factories in `companion object` that assign `<Aggregate>Id()` and `Clock.now()`.
- Validate invariants at creation and mutation; throw named `DomainError` subclasses (never `require`, `check`, or `error()`).
- Reference other aggregates by typed id only, never by object reference.
- Implement `equals` and `hashCode` by `id` (same concrete class and equal `id`).
- Persist state through a nested `data class Snapshot`, a `snapshot()` method, and `companion object { fun from(snapshot: Snapshot) }`.
- Write a custom `toString()` only when log context or redaction requires it (ids, kinds, sizes — never body text or secrets).
- Skeleton: [examples/Note.kt](examples/Note.kt).

## Repository
- Name the domain interface as a plural noun (`Notes`).
- Provide `add`, `findBy(id): <Aggregate>?`, and a default `get(id)` that throws `<Aggregate>NotFoundError`. Add other read methods only when a command needs them.
- Skeleton: [examples/Notes.kt](examples/Notes.kt).
- Implement `Jooq<Plural>` in `infrastructure/repositories/`:
  - Map snapshots to table rows and records back via `<Aggregate>.from(...)`.
  - Convert `Instant` ↔ `OffsetDateTime` in UTC (`atOffset(ZoneOffset.UTC)` / `toInstant()`).
  - Map enums with an exhaustive `when` in both directions; throw `IllegalStateException` on an unknown database value.
  - Catch `DataAccessException` on Postgres foreign-key violation (`23503`) matching the exact FK constraint name on `PSQLException`, and throw the referenced `<Aggregate>NotFoundError`.
  - Keep private mapping helpers inside the repository class body (stepdown order) and SQL constants in its `companion object`.
- Skeleton: [examples/JooqNotes.kt](examples/JooqNotes.kt).

## Migrations and jOOQ
- Add a new Flyway migration `V<n>__<description>.sql`; never edit an applied migration.
- When insertion ordering is required, use `BIGINT GENERATED ALWAYS AS IDENTITY` (never `max(position) + 1`).
- Stop and ask before adding indexes.
- Run `./gradlew generateJooq` after any migration change. Never edit generated jOOQ classes by hand.

## Tests
- Write sociable domain tests for invariants, equality, and clock-driven creation in `src/test/.../domain/<area>/`.
- Use `@ParameterizedTest` with `Named.of(...)` for input variants, and call `Clock.live()` in `@AfterEach` whenever a test stops the clock.
- Leave repository coverage to end-to-end tests unless a query has branching or logic they do not reach.

## Done when
*(Mechanical checks — layer imports, formatting, tests, and jOOQ drift — are verified by `ArchitectureTest`, `ktfmt`, and CI.)*
- [ ] Invariants live on the aggregate and throw named `DomainError` subclasses instead of `require`/`check`/`error()`.
- [ ] Other aggregates are referenced only by typed id, and `equals`/`hashCode` compare by `id`.
- [ ] Enum database conversions use exhaustive `when`, and FK handling checks the exact migration constraint name.
- [ ] Insertion ordering uses an identity column (never `max(...) + 1`), and no unrequested indexes were added.
- [ ] Custom `toString()` is added only where needed and never exposes body text or secrets.
- [ ] Domain tests cover invariants and equality and restore `Clock.live()` if stopped.
