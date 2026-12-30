---
id: D2
title: Target derived from TriG 1.2
status: decided
topic: grammar
depends: D1
summary: The target is TriG 1.2 from `block` down, minus implicit terms, plus mapped terms.
origin: google-doc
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

| Not allowed | Written instead |
| --- | --- |
| `ex:person(id) ex:address [ ex:city xsd:string(city) ]` ([invalid](../examples/invalid/blank-node-property-list.map)) | a node with a label, `_:addr(id)` ([Q8](q08-blank-nodes.md)) |
| `<< s p o >>` ([invalid](../examples/invalid/implicit-reifier.map)) | `<< s p o ~ r >>` |
| `s p o ~` ([invalid](../examples/invalid/bare-reifier.map)) | `s p o ~ r` |
| `s p o {\| q v \|}` ([invalid](../examples/invalid/annotation-without-reifier.map)) | `s p o ~ r {\| q v \|}` |

What a written reifier gives is in [Q17](q17-explicit-reifiers.md).

## Why

- `[ … ]` is a fresh blank node no row produces; there is nothing to map it to. A reifier
  that is not written is one too.
- Google Doc, points 2 and 8; production by production in
  [`origins.md`](../origins.md#target).

## History

- 2026-12-05 · Google Doc, p. 1 and 4: the target follows TriG 1.2 from `block` down, without what creates terms implicitly (`blankNodePropertyList`, `collection`), plus mapped terms; the suggested first step. Recorded as decided.
- 2026-12-06 · Proposed: the derivation production by production in [`origins.md`](../origins.md#target); grammar v0.1. TriG 1.2's implicit reifiers fall under the same rule.
- 2026-12-30 · Moved here from Q17 after the fifth review of the PR: why implicit reifiers are left out, with the examples. The decision is the same.
