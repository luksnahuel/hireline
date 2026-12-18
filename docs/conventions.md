# Conventions

Goal: code that is cheap to change (high cohesion, low coupling, readability).

1. **Simple design** (Kent Beck, in priority order): (1) passes the tests, (2) reveals intention, (3) no duplication of knowledge (merge only code changing for the same reason), (4) fewest elements / YAGNI (no unused class, repository method, config option, or extension point). Prefer the most direct solution (KISS).
2. **Explicitness over magic:** No hidden conventions, scanning, or invisible library defaults.
3. **Code speaks the domain:** Name concepts and rules in domain language, not transport, SQL, or mechanism terms.
4. **One level of abstraction:** Every class and function — domain services, use cases, clients, and repositories — either orchestrates policy or does detail work (algorithms, wire parsing, persistence, formatting, protocol), never both. Extract a focused collaborator instead of deep private helper chains or tramp parameters.
5. **Least astonishment & CQS:** Queries have no side effects. State-mutating commands never return a cryptic `Boolean` (return `Unit` or a self-describing domain outcome) and never bump timestamps (`updatedAt`) when state is unchanged.
6. **A type earns its place with a rule:** Avoid primitive obsession without inventing empty wrappers.
7. **Rich domain model:** Business rules live on domain objects, not in use cases or controllers.
8. **Tidy first, as its own commit:** Make small behavior-preserving cleanups in a separate commit when it lowers total cost; skip speculative tidying and never add unrelated changes or TODOs.
9. **Explicit failures:** Never swallow exceptions or add generic fallbacks. Preserve causes. Signal broken business rules with named `DomainError` subtypes (distinct type whenever callers handle a failure distinctly).
10. **No comments:** Rename or extract until code explains itself; comment only an external *why*.
11. **Readability first:** Pick the option requiring less context to understand.
