---
id: D5
title: IRI classes declared separately
status: decided
topic: structure
depends: D1
summary: IRI classes are declared on their own, not inline in mappings.
origin: meeting, note
---

## Options

| Option | Looks like | For | Against |
| --- | --- | --- | --- |
| Inline at the use | `ex:person/{id}(id)` in a mapping | nothing to look up | two uses, two classes |
| **A statement of its own** | `IRI CLASS ex:person(id int4) …` | one class, one place | a name to look up |

## Decision

```map
IRI CLASS ex:person(id int4)  ex:person/{id%6}

MAPPING TARGET ex:person(id) a foaf:Person . SOURCE hr.people
```

## Why

- Classes are disjoint unless declared overlapping ([Q24](q24-class-overlaps.md)):
  two inline copies of one template would be two disjoint classes over the same
  IRIs, and joins between them would silently find nothing.
- Meeting notes: "only IRI classes aside". Section or convention:
  [Q1](q01-document-structure.md).

## History

- before 2026-12-05 · Meeting: “only IRI classes aside”.
- 2026-12-05 · Supervisor's note, p. 4: IRI classes are disjoint by default, so keeping them together “will rather help”. Recorded as decided.
