---
id: D2
title: Target derived from TriG 1.2
status: decided
topic: grammar
depends: D1
summary: The target is TriG 1.2 from `block` down, minus implicit terms, plus mapped terms.
---

## Decision

- Start from TriG 1.2, production `block` and below.
- Drop what creates terms implicitly: `[ … ]`, `( … )`, `[]`, implicit reifiers.
- Allow a mapped term wherever a term may stand.

## Why

- Supervisor's note, points 2 and 8.
- `[ a foaf:Person ]` is a blank node no row produces.
- Derivation: [`trig-derivation.md`](../trig-derivation.md).
