---
id: Q26
title: Mappings without a source
status: leaning
topic: sources
depends: D1, Q2
question: How is a quad of constants mapped, which needs no table?
summary: "`SOURCE` may be left out when the target holds no mapped term."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| A dummy source (`SOURCE $$ SELECT 1 $$`) | no rule | noise; a virtual table for nothing |
| **No `SOURCE`** | says what it is | the loader must check no column is mapped |

## Proposal

```map
MAPPING
TARGET <http://example.com/iri/const> <http://example.com/iri/const> "1.0"^^xsd:double .
```

A triple of constants only belongs here also when it describes the rows of some
table: under a `SOURCE` it is a load error ([Q29](q29-duplicate-triples.md)).

## Why

The engine has `addQuadMapping(graph, subject, predicate, object)` without a
table, used by `r2r-mapping-example` and by dataset descriptions in production.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9), which maps constant quads. Proposed: `SOURCE` may be left out.
- 2026-12-26 · Proposed after the review of the PR: a constant triple under a `SOURCE` is an error (Q29).
