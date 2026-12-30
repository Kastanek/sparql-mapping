---
id: D7
title: Independent of the R2RML loader
status: decided
merged: D8, Q12
topic: scope
summary: A configuration comes from R2RML or from the language, never both, and the two loaders share no code.
origin: me
---

## Options

| Question | Option | For | Against |
| --- | --- | --- | --- |
| Configuration | from R2RML and the language together | reuse existing R2RML | blank-node segments, class and view names must be coordinated |
| | **from one or the other** | the loaders stay independent | no mixing |
| Code | depend on `r2rml` | reuse | its code is R2RML-specific, package-private and frozen with Phase 1 |
| | a shared module | reuse without the dependency | moves frozen code |
| | **write the helpers anew** | no coupling | some duplication (`SqlIdentifiers`, `ColumnTypeResolver`) |

## Decision

- A configuration comes from R2RML or from the language, never both.
- `mapping-language` neither depends on nor shares code with `r2rml`.

## Why

No input needs both, and mixing would need coordination of names and segments. Phase 1 is
frozen; a shared intermediate representation can come later. Both decided 2026-12-06.

## History

- 2026-12-05 · Proposed: open question Q12, whether the language shares an intermediate layer with the Phase 1 loader.
- 2026-12-06 · I decided: the mapping language is independent and will not be combined with R2RML.
- 2026-12-06 · I decided: completely separate code (D8). Closes Q12.
- 2026-12-30 · D8 merged into this item after the fifth review of the PR. Both decisions are the same.
