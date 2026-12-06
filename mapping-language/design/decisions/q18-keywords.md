---
id: Q18
title: Statement keywords
status: leaning
topic: grammar
depends: Q1, Q16
question: Which keywords introduce statements, and how are they written?
summary: "`IRI CLASS`, `MAPPING`/`TARGET`/`SOURCE`, case-insensitive as in TriG."
---

## Proposal

| Keyword | Why this one |
| --- | --- |
| `IRI CLASS` | the engine's term; Virtuoso's `create iri class` |
| `MAPPING` / `TARGET` / `SOURCE` | Ontop's `mappingId` / `target` / `source` |
| `IMPORT` | — |

- Case-insensitive, as TriG's `PREFIX` and `GRAPH`.
- Not reserved inside arguments ([Q16](q16-column-names.md)).
