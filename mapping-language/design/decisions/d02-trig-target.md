---
id: D2
title: Target derived from TriG 1.2
status: decided
topic: grammar
depends: D1
summary: The target is TriG 1.2 from `block` down, minus implicit terms, plus mapped terms.
origin: note
---

## Options

| Option | For | Against |
| --- | --- | --- |
| A syntax of our own | free hand | one more syntax to learn |
| **TriG 1.2 from `block` down, minus implicit terms** | known; graphs, triple terms and reifiers for free | constructs that create terms must go |

## Decision

TriG 1.2 from `block` down, without `[ … ]`, `( … )`, `[]` and implicit
reifiers; a mapped term may stand wherever a term may.

```map
TARGET
    GRAPH ex:dept(dept) {
        ex:person(id) ex:worksOn ex:project(dept, no) .
    }
```

What `GRAPH` means for the default graph differs from TriG:
[Q28](q28-default-graph.md).

Not allowed: `ex:person(id) ex:address [ ex:city xsd:string(city) ] .`

## Why

- `[ … ]` is a fresh blank node no row produces; there is nothing to map it to.
- Supervisor's note, points 2 and 8; production by production in
  [`trig-derivation.md`](../trig-derivation.md).

## History

- 2026-12-05 · Supervisor's note, p. 1 and 4: the target follows TriG 1.2 from `block` down, without what creates terms implicitly (`blankNodePropertyList`, `collection`), plus mapped terms; the suggested first step. Recorded as decided.
- 2026-12-06 · Proposed: the derivation production by production in [`trig-derivation.md`](../trig-derivation.md); grammar v0.1.
