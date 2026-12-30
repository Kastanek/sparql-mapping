---
id: Q17
title: Reifiers and annotations
status: leaning
group: second
topic: grammar
depends: D2, Q8, Q13
question: Which triples do `~ r`, `<< s p o ~ r >>` and `{| … |}` give?
summary: "As in TriG: `~ r` adds `r rdf:reifies <<( s p o )>>`, `{| q v |}` adds `r q v`; `<< s p o ~ r >>` does not state `s p o`."
origin: google-doc, proposal
---

## Context

A reifier is always written ([D2](d02-trig-target.md)). This is about the triples it stands for.

## Options

| Option | For | Against |
| --- | --- | --- |
| Only `r rdf:reifies <<( s p o )>>` | every triple is written | the triple is written twice |
| **TriG's shorthand** | known from TriG and SPARQL 1.2 | the reader has to know what it adds |

## Proposal

| Written | Triples |
| --- | --- |
| `s p o ~ r .` | `s p o` and `r rdf:reifies <<( s p o )>>` |
| `s p o ~ r {\| q v \|} .` | the same and `r q v` |
| `<< s p o ~ r >> q v .` | `r rdf:reifies <<( s p o )>>` and `r q v`, but **not** `s p o` |

```map
# states that the person works on the project, and since when
ex:person(person) ex:worksOn ex:project(dept, no)
    ~ _:assignment(id) {| ex:since xsd:date(start, zone) |} .

# says since when, without stating that the person works on it
<< ex:person(person) ex:worksOn ex:project(dept, no) ~ _:assignment(id) >>
    ex:since xsd:date(start, zone) .
```

- All of them are in the graph the shorthand is written in: inside `GRAPH g { … }` in `g`.
- Each is a quad mapping of its own, so a NULL drops them one by one
  ([Q13](q13-partial-null.md)). With `start` NULL only `ex:since` goes. With `no` NULL the
  triple and its `rdf:reifies` go, and `ex:since` stays on a node that reifies nothing; a
  `WHERE` leaves such rows out.
- In a join the reified triple takes all its columns from one table: it is a triple term, one
  position of the quad ([rejected](../examples/rejected/reified-triple-across-join.map)). The
  triple alone may take them from two, and the reifier may come from another table than the
  triple it reifies (tried on the engine's `next`, `4e6e749f`).

## Why

The engine reads the same shorthand in a query the same way (`QueryVisitor`), so what is
written in a mapping is found by the same text in a query.

## History

- 2026-12-05 · Google Doc, p. 1: no syntax that creates terms implicitly.
- 2026-12-06 · Proposed: TriG 1.2's implicit reifiers fall under the same rule ([`origins.md`](../origins.md#target)).
- 2026-12-30 · Proposed after the fifth review of the PR: the item said that a reifier is written, but not which triples it gives, in which graph, and what a join allows. Why implicit reifiers are left out moved to D2.
