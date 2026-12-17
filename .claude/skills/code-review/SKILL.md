---
name: code-review
description: Performs a senior software craftsmanship review of a diff in a pure-Kotlin hexagonal DDD codebase, focusing strictly on domain modeling, cohesion, coupling, persistence correctness, readability, test trustworthiness, and Broken Windows that mechanical checks cannot catch. Use before finalizing a milestone or commit, or when asked to review changes.
---

# Senior software craftsmanship review

## Scope: human judgment only
Skip everything already enforced by the build (`ktfmtCheck`, `ArchitectureTest`, `WiringTest`, `HarnessTest`): formatting, import sorting, layer imports, zero `*Kt` procedural files, raw `require`/`check` in domain, direct wall-clock calls, missing `Bus` wiring, and doc link checks. Spend 100% of review attention on design quality, correctness, and maintainability that static rules cannot see.

## Review lenses

### 1. Domain modeling and Tell, Don't Ask
- **Prompt pushback (Blocker):** if a task prompt prescribes a shape that violates `docs/conventions.md` (such as a mystery-boolean mutator, a test-only production helper, or a blind `updatedAt` bump on unchanged state), stop and flag it instead of obeying it blindly.
- **Rich vs. anemic domain:** Are business rules enacted inside the domain object or leaked into use-case handlers and controllers?
- **Tell, Don't Ask:** Does a caller inspect flags, status codes, or subtype chains (`when (error)`) to make decisions that belong as behavior or properties on the object itself?
- **Ubiquitous language:** Do class, method, and error names speak the domain rather than transport, SQL, or framework mechanics?
- **Error precision:** When callers or adapters must handle two failures differently, does each failure have its own named `DomainError` or capability error subtype?
- **Primitive obsession vs. YAGNI:** Does every new type earn its place with a rule, and are we avoiding speculative abstractions or unused extension points?

### 2. Cohesion, coupling, and one level of abstraction
- **Collaborators over procedural helper chains:** Apply one level of abstraction to *every* class (domain services, platform clients, repositories — not just handlers and controllers). Flag classes that mix policy/orchestration with low-level algorithms or wire parsing, deep private helper chains, or tramp parameters threaded through helpers.
- **Thin orchestrators:** Does each command handler orchestrate at one level of abstraction, delegating translation/payload building to a focused class and persistence to repositories?
- **Thin controllers:** Do controllers stick strictly to routing, header checks, JSON parsing, one `Bus` dispatch, and delegating streaming/protocol mechanics to dedicated webapi classes?
- **Duplicated knowledge vs. coincidental similarity:** Are parallel `when` switches or split mappings consolidated when they change for the same reason, while unrelated shapes stay separate?
- **Object design:** Are stateless utilities turned into proper instantiated collaborators rather than ambient global `object` singletons (except genuine process-wide hooks like `Clock`)?

### 3. Persistence, concurrency, and failure safety
- **Component data ownership:** Does any infrastructure adapter write to tables owned by another component?
- **Unnecessary queries:** Does an insert command load a parent aggregate solely to check existence instead of mapping the DB FK (`23503`) with exact constraint matching?
- **Ordering and transactions:** Does insertion order use an identity sequence (never `max + 1`)? Are multi-statement mutations wrapped in transactions so partial state cannot leak on failure?
- **Upserts and transactional batching:** Do upserts share one column mapping between `INSERT` and `DO UPDATE` (never copy-paste column lists)? Do multi-row inserts batch inside the transaction rather than running per-row statements in a loop?
- **Stream, socket, and lifecycle cleanup:** Are `AutoCloseable` streams, pools, and HTTP clients closed on both success and failure paths (including startup failures)? Are concurrent writes to shared response streams (e.g., data thread vs. heartbeat thread) properly synchronized without deadlock?
- **Secret and error redaction:** Does any `toString()`, log line, or HTTP/SSE error payload leak raw upstream error bodies, API keys, credentials, or free-text user content?

### 4. Test trustworthiness and pyramid discipline
- **Right layer:** Are business rules tested in fast sociable use-case tests rather than slow HTTP tests? Is `ApiTest` limited to one happy path per endpoint plus controller-only HTTP/SSE semantics?
- **Fixture hygiene:** Do tests build state via `ScenarioBuilder` and realistic `*Examples` rather than HTTP setup chains or placeholder strings?
- **Liskov parity:** Do `Memory*` repositories store snapshots, rebuild fresh instances on read, enforce any named repository-contract uniqueness `DomainError`, and pass the exact same `*ContractTest` as `Jooq*` while leaving DB-only schema checks (FKs, cascades, column types/dimensions) in `Jooq*Test`?
- **Guard and branch coverage:** Is every new `if (...) throw`, validation guard, or fallback branch in the diff covered by a behavioral test — or removed as dead code?
- **Contract and assertion hygiene:** Do repository contract tests assert full `snapshot()` equality after updates and round-trip nullable/empty optional fields? Do tests assert typed errors and contract properties (retryability, redacted client messages) rather than brittle internal diagnostic prose, and check `assertNotSame` / mutation isolation only on mutable aggregates (not immutable values)?
- **Platform test isolation:** Do platform capability tests stay independent of generated component tables and sibling platform capabilities?
- **Classicist fakes:** Are multi-step scenarios driven by staged response sequences rather than brittle call-count assertions? Are outbound inspections limited to true outbound requirements?
- **Honesty:** Are there any weakened assertions, skipped/dropped tests, or test-only hacks hardcoded into production code (such as test-short timeouts)?

### 5. Readability and Broken Windows
- **Stepdown order:** Public API at top, private helpers below in reading order, logger at bottom of class body, constants in `companion object` at bottom.
- **Zero comments unless external why:** Flag comments that explain *what* code does instead of extracting a clearly named method or constant.
- **No dead code or partial cleanups:** Every unused helper, orphaned file, or leftover debug hook is removed cleanly.

## Anti-patterns (Good vs. Bad)

### Mystery-boolean mutator and blind timestamp bump
```kotlin
// Bad: cryptic Boolean return and blind updatedAt bump even when nothing changed
fun updateFrom(details: NoteDetails): Boolean {
    val contentChanged = details.contentHash != contentHash
    this.details = details
    updatedAt = Clock.now()
    return contentChanged
}

// Good: explicit domain outcome; Unchanged leaves state and updatedAt untouched
enum class NoteChanges {
    Unchanged,
    MetadataUpdated,
    ContentChanged,
}

fun updateFrom(details: NoteDetails): NoteChanges {
    if (details == this.details) return NoteChanges.Unchanged
    val outcome =
        if (details.contentHash != contentHash) {
            NoteChanges.ContentChanged
        } else {
            NoteChanges.MetadataUpdated
        }
    this.details = details
    updatedAt = Clock.now()
    return outcome
}
```

### Test-only methods on production ports
```kotlin
// Bad: production repository port exposes methods called only by tests
interface Notes {
    fun findByExternalId(source: String, externalId: String): Note?
    fun saveWithTags(note: Note, tags: List<NoteTag>)
    fun tagsOf(noteId: NoteId): List<NoteTag> // test-only
    fun delete(id: NoteId) // test-only
}

// Good: production port stays minimal; test inspection lives in src/test
interface Notes {
    fun findByExternalId(source: String, externalId: String): Note?
    fun save(note: Note)
    fun saveWithTags(note: Note, tags: List<NoteTag>)
}

// In src/test/.../MemoryNotes.kt
fun tagsOf(noteId: NoteId): List<NoteTag> = tagsByNoteId[noteId].orEmpty()

// In src/test/.../JooqNotesTest.kt
val savedTags = db.dsl.selectFrom(NOTE_TAGS).where(NOTE_TAGS.NOTE_ID.eq(note.id.value)).fetch()
```

## Output format
Inspect the full `git diff` and report findings grouped by severity:
- **Blocker:** correctness bug, concurrency race, data/secret leak, weakened test, or unchallenged prompt prescription violating `docs/conventions.md` — must fix or flag before commit.
- **Design:** coupling, abstraction leak, anemic modeling, or pyramid violation worth fixing now.
- **Polish:** minor naming, clarity, or stepdown cleanup.

For each finding, cite the exact file and line range, explain *why* it harms correctness or changeability, and give the concrete fix. If no real issues remain, say so plainly without inventing nitpicks.
