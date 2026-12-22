---
id: Q24
title: Overlapping IRI classes
status: leaning
topic: iri
depends: Q9, D5, Q10
question: How does a document say that two IRI classes may share IRIs?
summary: "A statement `OVERLAP ex:a, ex:b`, anywhere in the document."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| A clause of `IRI CLASS` | next to the class | one direction in one file |
| **A statement `OVERLAP a, b`** | symmetric; classes may live in different files | a separate line to find |

## Proposal

```map
IRI CLASS cls:anyCompound(iri varchar) IN common.compounds(iri)
OVERLAP cls:anyCompound, pubchem:compound
```

## Why

A wrong disjointness silently drops results, so the declaration should be a
visible statement, not a side clause.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9). Proposed: a statement of its own.
