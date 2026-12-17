# Architecture

hireline is a modular monolith of hexagonal components. It is deployed as one unit. Each business component has its own domain, app and infrastructure layers, and dependencies point toward the centre.

## Principles
From Kamil Grzybek, "Modular Monolith: A Primer" (2019), and Herberto Graça, "Explicit Architecture" (2017). The rules below cover today's cases. When no rule covers a case, decide by these principles.

- **One deployment unit.** A single process.
- **A module is a business capability, not a technical layer.** It has everything it needs to provide its features.
- **Independence.** A module has few and weak dependencies, and depends only on stable modules.
- **A contract, everything else hidden.** A module is reached only through its entry point; "encapsulation is an inseparable element of modularity".
- **Dependencies point toward the centre.** The domain depends on nothing outside it except the shared kernel. Ports belong to the core; adapters belong outside.
- **A component never changes data it doesn't own.**

## Components
- `chat` and `postings` exist now. A component is created when its first code lands.
- Packages by component: `core/<component>/{domain,app,infrastructure}`.
- A component reaches another only through that component's contract: its app-layer commands, queries and DTOs. Only the component's `infrastructure` imports them, in an adapter that implements a port the component owns. A component never imports another's `domain` or `infrastructure`.
- A component writes only its own tables.

## Layers inside a component
- `domain`: model, value objects, and repository interfaces. A repository is a domain concept, not only a port. It imports nothing outside its own component's domain and the shared kernel.
- `app`: the contract (commands, queries, DTOs, and return stream models) and command handlers. It imports only its own component's domain, depth-1 `platform` capability contracts (`platform/<capability>/`, excluding `Bus`) directly instead of duplicating them as component ports, `kotlinx.serialization`, and SLF4J logging (`org.slf4j`). Its DTOs are `@Serializable`: they're the wire models, and driving adapters don't copy them.
- `infrastructure`: driven adapters (repositories and cross-component adapters) and pure-read query handlers. Both may use `platform` and `infrastructure.jooq.generated`.

## Shared kernel and platform errors
- `core/sharedkernel` holds the base domain error types every component's domain extends: `DomainError` (400) and `NotFoundError` (404). `NotFoundError` extends `DomainError`, and so does every later base type. A new base type comes only when a rule needs a status the existing ones don't give.
- `platform/errors` holds the base upstream failure types that platform capability errors extend: `UpstreamError` (502), `UpstreamTimeoutError` (504), and `UpstreamRateLimitedError` (503). Each `UpstreamError` carries a client-safe `clientMessage` while keeping raw provider details internal for logs.
- Driving adapters map domain and upstream errors strictly by their base types (`core/sharedkernel` and `platform/errors`), never by a component's or capability's concrete error class. Anything else is a 500.
- The response body carries the error's class name and its message (`clientMessage` for `UpstreamError`). The class name is part of the API: renaming an error class is renaming a public name.
- `core/sharedkernel` also holds `Id`, the base of every typed id: a UUID v7 made by the domain, so ids sort by creation time. A raw id that isn't a UUID is an `InvalidIdError` (400).

## Commands and queries
- A command changes state. A query only reads, and changes nothing.
- Asking the chat is a command: it stores messages and spends tokens. The retrieval inside it is a query.
- Commands go through the domain.
- A query that is only a read goes straight from the database to its DTO: no use-case logic, no domain, no repository.
- A pure-read query handler lives in `infrastructure` and queries the database directly. Its query class and DTO stay in `app`, as part of the contract, so `app` never imports the database.

## Outside the core
- Driving adapters live outside `core`, one top-level package each (`webapi`).
- Driving adapters (`webapi` now; MCP and the scheduler later) send commands and queries through the bus. They import only `platform/bus`, `platform/errors` (`UpstreamError` hierarchy), the app layer's commands, queries and DTOs, and `core/sharedkernel`'s `DomainError` types. They never import `domain`, `infrastructure`, `platform/llm`, or any concrete capability or provider sub-package.
- Commands, queries and their results carry only primitives and DTOs made of primitives. A command's result may also be a stream of primitives that the caller reads and closes. No domain type crosses the entry point except an error that extends `DomainError`, thrown through it. Handlers turn primitives into value objects, so validation runs in the core the same way for every caller.
- `platform`: reusable, business-agnostic technical capabilities (`bus/`, `errors/`, `upstream/`, `time/`, `llm/`, `embeddings/`). `errors/` holds only the upstream error hierarchy that driving adapters map; `upstream/` holds the shared retry policy and provider-error helpers that provider clients use. Every capability puts its contract at depth-1 (`platform/<capability>/`, which `core/*/app` may import, excluding `Bus`) and concrete provider implementations in a sub-package (`platform/<capability>/<provider>/`, wired only by `HirelineApp`). It imports no component, no driving adapter, no `startup`, and no generated jOOQ classes.
- `startup`: process boot wiring (env settings, DB pool, retry, migrations) used only by `HirelineApp` and `Main.kt` (and test bootstrap). It depends only on `startup`, `platform`, and libraries.
- `infrastructure.jooq.generated`: hireline's generated jOOQ table and record classes, used only by `core/*/infrastructure`.
- `HirelineApp.kt` and `Main.kt`: the composition root, the only place that imports everything. `HirelineApp.wireBus(...)` registers every handler explicitly, one line per handler: no annotations, no classpath scanning.

## Command/query bus
- Added with the first use case.
- Why: one pipeline for cross-cutting concerns and one entry point for every delivery mechanism. The indirection is worth it.

## How each rule is enforced
- Architecture and wiring tests (`ArchitectureTest`, `WiringTest`): layer imports, DDD/OO invariants, and complete `Bus` handler registration.
- Review: writes to another component's tables, and no business logic in driving adapters.
- Parked until a second component has tables: splitting the generated table classes by component (a schema per component, or a codegen rule), so that table access shows up as imports.
