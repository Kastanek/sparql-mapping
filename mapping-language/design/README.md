# Mapping language — design workspace

Working area for designing the custom relational-to-RDF mapping language (thesis
Phase 2). Nothing here is final until it is recorded as decided in
[`decisions.md`](decisions.md); the Java code of this module follows the design,
not the other way round.

| File | Contents |
| ---- | -------- |
| [`inputs.md`](inputs.md) | What the design starts from: the assignment, the supervisor's design note and e-mail, meeting notes, prior art (Ontop) |
| [`engine-analysis.md`](engine-analysis.md) | How the proposed constructs map onto the engine's `next` API, and what the engine offers that the proposal does not cover yet |
| [`decisions.md`](decisions.md) | Decision log: what is decided (D*n*) and what is open (Q*n*), with the current leaning |

## How we iterate

- One topic per file once a topic outgrows `decisions.md` (e.g. `grammar.md`,
  `term-mappings.md`, `sources.md`, `files-and-imports.md`).
- Every open question gets a `Q` number in `decisions.md`; when it is settled it
  moves to the decided list as a `D` entry that says *why*, and links the
  discussion it came from (meeting, e-mail, prototype).
- Example mapping documents go to `examples/` as soon as there is syntax to write
  them in; the programmatic configurations of `r2r-mapping-example` and the
  production configurations of `repos/server/config` are the coverage targets
  they are checked against.

## Baseline

- Engine: `repos/sparql` branch `next`, commit `4e6e749f` (2026-12-05).
- Phase 1 (R2RML loader): module `../r2rml`, branch `engine-next`.
