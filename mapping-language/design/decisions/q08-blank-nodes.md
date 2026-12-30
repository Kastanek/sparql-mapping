---
id: Q8
title: Blank nodes and segments
status: leaning
group: second
topic: bnodes
depends: D3, D7, Q10
question: What do `_:x` and row-dependent blank nodes mean, and who picks their segments?
summary: "`_:x` is one node, `_:x(col)` one per value; the segment is a hash of the root document and the label; one column in v1."
origin: google-doc, me, proposal
---

## Context

The engine's blank node is a pair *(segment, value)*. Mappings with one segment
join on the value; different segments never meet. Segments from 0 up are free
for mappings (the engine uses negative ones).

## Options

| Question | Options | Chosen |
| --- | --- | --- |
| Segment of a label | order of appearance · alphabetical · hash of the label · **hash of the root document's IRI and the label** | hash of both |
| Several columns `_:x(a, b)` | string encoding · a new class · **not in v1** | not in v1 |

## Proposal

| Written | Meaning | Engine |
| --- | --- | --- |
| `_:dataset` | one node for all rows | `ConstantBlankNodeMapping`, the label's segment, value 0 |
| `_:addr(ssn)` over `int4` | one node per value | `IntBlankNodeInSegmentClass` |
| `_:addr(code)` over `varchar` | one node per value | `StrBlankNodeInSegmentClass` |

```map
ex:person(ssn) ex:address _:addr(ssn) .     # in people.map
_:addr(ssn) ex:city xsd:string(city) .      # in addresses.map: the same nodes
```

A label means the same nodes in all files; one label keeps one SQL type, and
is either constant (`_:x`) or per value (`_:x(col)`), not both
([rejected](../examples/rejected/bnode-constant-and-per-value.map)). The segment is
the hash of the root document's IRI and the label, with the sign bit cleared: the
engine's own blank nodes (`BNODE()`, `CONSTRUCT`, `SERVICE`) use negative
segments. The root document is the one the deployment names, so all files it
imports share their labels, while two configurations merged by `addService`
([Q10](q10-files-and-imports.md)) keep theirs apart. A wider integer than `int4`
is narrowed by the author, `_:x($$ c::int4 $$)` ([Q7](q07-constant-arguments.md)),
as the engine's class takes `int4` only. Two labels with one hash, or two columns, are load errors
([rejected](../examples/rejected/bnode-two-columns.map)).

## Why

A hash does not change when files are added or imported in another order; the
order of appearance would renumber every label after the change. With the label
alone, `_:addr(5)` of two unrelated documents would become one node once their
configurations are merged, since `addService` does not touch segments.

## Still open

Whether blank-node values are shown to users as stable labels; if not, the
hash only has to be stable within one deployment (moving the root document
changes it).

Two labels of two merged documents may still share a hash (31 bits); neither
loader can see it. A check in `addService` would need the engine.

## History

- 2026-12-05 · Google Doc, p. 1: `_:id` “will be a bit tricky … but this should be supported”.
- 2026-12-06 · I asked how segments are assigned. Proposed: `_:x` is one node, `_:x(col)` one per value, one segment per label.
- 2026-12-12 · I added the options for numbering across imports and for `_:x(a, b)`, among them “only one column in v1”.
- 2026-12-12 · Proposed: the segment is a hash of the label, stable across imports; one column in v1.
- 2026-12-26 · Proposed after checking the engine's blank-node classes: a non-negative hash, `int4` or `varchar` only, the segment and value of `_:x`, a label either constant or per value.
- 2026-12-26 · Proposed after the review of the PR: the root document's IRI in the hash, so that merged configurations do not share blank nodes.
