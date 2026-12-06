---
id: D8
title: No code shared with r2rml
status: decided
topic: scope
depends: D7
summary: The module does not depend on `r2rml`; helpers are written anew.
---

## Decision

- `mapping-language` neither depends on nor shares code with `r2rml`.
- Helpers are rewritten, at most modelled on `SqlIdentifiers` / `ColumnTypeResolver`.

## Why

- The `r2rml` code is R2RML-specific, package-private and frozen with Phase 1.
- Decided 2026-12-06; closes the former Q12.
