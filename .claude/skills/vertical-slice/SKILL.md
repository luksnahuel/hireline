---
name: vertical-slice
description: Guides outside-in delivery of an end-to-end vertical feature slice across a hexagonal DDD modular monolith, deriving minimal domain and repository APIs strictly from real callers. Use when building a feature across use cases, domain, persistence, external adapters, and HTTP endpoints.
---

# Deliver a vertical slice outside-in

## Read first
Before writing code, check `docs/workflow.md`, `docs/architecture.md`, `docs/conventions.md`, `docs/shapes.md`, and `docs/testing.md`. Follow their rules without duplicating them here, and combine with [`add-usecase`](../add-usecase/SKILL.md), [`add-aggregate`](../add-aggregate/SKILL.md), [`write-tests`](../write-tests/SKILL.md), and [`code-review`](../code-review/SKILL.md) as needed.

## Core rule: derive inside from outside
Never invent aggregate methods, repository ports, or typed-ID constructors in a vacuum. Design every inner API strictly from the real production caller that invokes it, so zero speculative methods or test-only hooks enter production code.

## Outside-in sequence

### 1. Define the caller contract, outcomes, and failure semantics first
- Follow the ephemeral spec gate in `docs/workflow.md`: present a compact overview table (`Scenario | Expected outcome`) with realistic concrete examples and observable outcomes (never call counts), and wait for approval before writing production code.
- Define commands, queries, primitive DTOs, driven ports, and failure rules up front:
  - Which failures abort the operation immediately (e.g., permanent auth/config errors or upstream feed outages)?
  - Which per-item failures are isolated and reported without corrupting existing persisted state?
  - Which inputs represent a no-op (zero unnecessary database writes, zero unnecessary external calls, no timestamp bump)?

### 2. Design only the domain and repository APIs the real caller invokes
- Add an aggregate method, value object, typed-ID constructor, or repository operation **only** when a real production command, query, or composition-root caller calls it.
- Even when merging an incremental dark slice to trunk ahead of its caller, derive every method from the concrete planned caller — never invent speculative CRUD methods (`delete`, `findById`, `get`, unused forwarding getters) or test-only hooks.
- When a state-mutating domain method has multiple outcomes the caller branches on, return a self-describing domain outcome (enum or sealed type) rather than a `Boolean`, and leave state and timestamps (`updatedAt`) untouched on no-op inputs.
- Keep external I/O (HTTP calls, embeddings, LLM requests) outside database transactions so locks are never held across network waits and transient upstream failures never corrupt persisted rows.

### 3. Wire thin adapters, pure-read queries, controllers, and lifecycle cleanup
- Implement driven adapters in `infrastructure/` (repositories, external source adapters, pure-read query handlers) at one level of abstraction — split wire parsing, markup cleaning, or hashing into focused collaborators.
- Keep pure-read queries straight from the database to DTOs without loading domain aggregates or repositories.
- Keep driving controllers thin: route declaration, request parsing, single `Bus` dispatch, and response mapping.
- Wire every handler, adapter, and controller explicitly in the composition root, and close every `AutoCloseable` resource (HTTP clients, connection pools) cleanly on both shutdown and startup-failure paths.

### 4. Keep test-only inspection in `src/test`
- Never add methods to a production aggregate or repository port solely so tests can assert state.
- Put test-only inspection helpers on `Memory<Plural>` (under `src/test/.../testsupport/`) or query tables directly in `Jooq<Plural>Test` / `DbTest`.
- Cover each approved scenario at the lowest, fastest layer of the test pyramid (`docs/testing.md`): domain tests, fast sociable use-case tests, fast adapter tests against in-process fake servers, shared repository contract tests, rollback `DbTest` query tests, and thin `ApiTest` routes.

### 5. Self-audit and verify
- Run the [`code-review`](../code-review/SKILL.md) self-audit on the full `git diff` and resolve every real finding, pruning any dead or speculative APIs.
- Run `./console verify` and confirm every approved scenario passes before stopping at ready to commit.

## Done when
- [ ] Every approved scenario from the ephemeral spec is implemented at the right pyramid layer and passes in `./console verify`.
- [ ] Every public method on new or evolved aggregates, typed IDs, and repository ports is called by real production code (zero speculative or test-only production APIs).
- [ ] Pure-read queries bypass the domain and map directly to DTOs; external I/O stays outside DB transactions.
- [ ] Every `AutoCloseable` resource created during startup is closed on both shutdown and startup-failure paths.
- [ ] The full diff passed the `code-review` self-audit and `./console verify`.
