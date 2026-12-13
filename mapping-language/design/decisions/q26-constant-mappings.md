---
id: Q26
title: Mappings without a source
status: leaning
topic: sources
depends: D1, Q2
question: How is a quad of constants mapped, which needs no table?
summary: "`SOURCE` may be left out when the target holds no mapped term."
---

## Options

| Option | For | Against |
| --- | --- | --- |
| A dummy source (`SOURCE $$ SELECT 1 $$`) | no rule | noise; a virtual table for nothing |
| **No `SOURCE`** | says what it is | the loader must check no column is mapped |

## Proposal

```map
MAPPING
TARGET <http://example.com/iri/const> <http://example.com/iri/const> 1.0e0 .
```

## Why

The engine has `addQuadMapping(graph, subject, predicate, object)` without a
table, used by `r2r-mapping-example` and by dataset descriptions in production.
