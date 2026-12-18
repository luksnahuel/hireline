# Architecture

Modular monolith of hexagonal business components (`core/<component>/{domain,app,infrastructure}`). Dependencies point toward the centre.

## Principles
From Kamil Grzybek ("Modular Monolith") and Herberto Graça ("Explicit Architecture"):
- **Capability modules:** Each component owns everything for its features.
- **Encapsulation:** Reach another component only via its `app` contract (commands, queries, DTOs) through an adapter in the caller's `infrastructure` implementing a port the caller owns.
- **Data ownership:** Each component owns its tables and never mutates data owned by another component.
- **Explicit wiring:** Register every handler explicitly in `HirelineApp.wireBus(...)` — no annotations or classpath scanning.

## Boundary & errors
- **Primitives at the boundary:** Commands, queries, and results carry only primitives, `@Serializable` DTOs, or closeable primitive streams. Handlers parse primitives into typed IDs and value objects so validation runs identically for every driving adapter.
- **Public error names:** Driving adapters map errors strictly by base type (`DomainError` → 400, `NotFoundError` → 404; `UpstreamError` → 502, `UpstreamRateLimitedError` → 503, `UpstreamTimeoutError` → 504; else 500). Response bodies expose the error class name (`clientMessage` for `UpstreamError`), making error names public API. Add a new base type only when a rule needs an unrepresented HTTP status.

## CQRS
- **Commands** change state (including spending tokens or storing messages) through domain objects and repositories.
- **Pure-read queries** read without side effects straight from jOOQ to DTOs in `infrastructure/queries` — no aggregates, no repositories, no use-case logic. Their query and DTO live in `app`.
