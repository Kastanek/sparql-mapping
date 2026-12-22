---
id: Q21
title: Procedures
status: leaning
topic: extensions
depends: Q9, Q14, Q20, Q25
question: How is a procedure (a set-returning SQL function called from a graph pattern) declared?
summary: "`PROCEDURE p(param class [= default], …) RETURNS class(fields) AS schema.fn`, or a list of named results."
origin: me, proposal
---

## Options

| Question | Options | Chosen |
| --- | --- | --- |
| Result | a list of `(name, class, fields)` · **the mapped-term form `class(fields)`** | mapped term |
| Result of several classes (integrated SACHEM) | a `CASE` · **alternatives `a(x) \| b(y)`** | alternatives |
| SACHEM's hidden `#index` | a parameter with a strange IRI · **`FIXED`** | `FIXED` |

## Proposal

```map
PROCEDURE range:generate(
    range:from xsd:decimal,
    range:to   xsd:decimal,
    range:step xsd:decimal = 1                     # a default
)
RETURNS xsd:decimal(value)                         # the single unnamed result
AS example.range_table

PROCEDURE sachem:scoredSubstructureSearch(
    FIXED             xsd:string        = "pubchem",              # not settable by a query
    sachem:query      xsd:string,
    sachem:searchMode sachem:searchMode = sachem:substructureSearch
)
RETURNS (
    sachem:compound pubchem:compound(compound) | chembl:compound(chembl_id),
    sachem:score    xsd:double(score)
)
VOLATILE
AS sachem.substructure_search_stub
```

Parameters keep the SQL function's argument order; `SPECIALIZED BY JAVA "…"`
sets a `ProcedureSpecializer` ([Q25](q25-java-references.md)).

## Why

`class(fields)` is already how the language says "these columns are this
term", here over the result row; the same reading for mappings and results.

## Still open

`FIXED` gets a generated name no query can write; an unnamed parameter in the
engine would be cleaner. The supervisor's call.

## History

- 2026-12-12 · I set the goal to cover the procedures of `r2r-mapping-example` (Q9). Proposed: `PROCEDURE … RETURNS`; `FIXED` from production's SACHEM `#index`.
