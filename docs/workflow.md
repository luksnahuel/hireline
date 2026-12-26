# Workflow

## Gates
**A one-way door is the developer's; a two-way door is the session's.** A one-way door is costly or impossible to undo (an applied migration, deleted or externally sent data, a public name other code relies on, reprocessing stored data). Stop at any one-way door; decide two-way doors yourself and report them.

1. **Plan before code.** Align with the developer on what the feature does and how it fits (follow a design doc if provided).
2. **Ephemeral spec before each behavior.** Present a compact `Scenario | Expected outcome` overview table with concrete examples and observable outcomes (never call counts; inline Given-When-Then if ≤5 scenarios). Once approved, implement scenarios as JUnit tests at the right pyramid layer (`docs/testing.md`) — never commit `.feature` files.
3. **Stop and ask** before anything not covered by the approved plan/spec:
   - a table, column, or index;
   - a new library;
   - a new public domain name;
   - sending a new kind of data to an external service.

   A name written in an issue or a plan is a proposal until the developer approves that name. Reviewers check every new name against the conventions, approved or not.

Never add, install, or change a skill or plugin (ban, not a gate). Between gates, build autonomously.

## Definition of done
Report a behavior done only when backed by command output in the session:
1. `./console verify` passes and lists every approved scenario as passing.
2. Full `git diff` has been self-audited for design and craftsmanship findings and resolved.
3. No existing test was weakened, removed, or skipped.
4. No production special case exists solely to satisfy tests.
5. Any deviation from `docs/shapes.md` is reported with its reason.

Stop at ready to commit: report decisions made and anything skipped; do not start the next behavior; committing and pushing are the developer's call.

## How this harness grows
- Add a rule only when a mistake provides evidence; put any mechanically checkable rule into the build, not prose.
