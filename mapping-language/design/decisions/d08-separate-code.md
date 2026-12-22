---
id: D8
title: No code shared with r2rml
status: decided
topic: scope
depends: D7
summary: The module does not depend on `r2rml`; helpers are written anew.
origin: me
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Depend on `r2rml` | reuse | its code is R2RML-specific, package-private and frozen with Phase 1 |
| A shared module | reuse without the dependency | moves frozen code |
| **Write the helpers anew** | no coupling | some duplication (`SqlIdentifiers`, `ColumnTypeResolver`) |

## Decision

`mapping-language` neither depends on nor shares code with `r2rml`.

## Why

Phase 1 is frozen; a shared intermediate representation can come later.
Decided 2026-12-06; closes the former Q12.

## History

- 2026-12-05 · Proposed: open question Q12, whether the language shares an intermediate layer with the Phase 1 loader.
- 2026-12-06 · I decided: completely separate code. Closes Q12.
