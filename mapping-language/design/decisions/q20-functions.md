---
id: Q20
title: Extension functions
status: leaning
topic: extensions
depends: Q9, Q14, Q27
question: How is a SPARQL extension function backed by an SQL function declared?
summary: "`FUNCTION f(c1, c2, OPTIONAL c3) RETURNS c AS schema.fn`, flags `NULLABLE`, `VOLATILE`."
origin: me, proposal
---

## Options

| Question | Options | Chosen |
| --- | --- | --- |
| Shape | a Java call · **an SQL-like signature** | signature |
| Optional arguments | `[ … ]` · `?` per argument · **`OPTIONAL` before the first** | `OPTIONAL` |
| Flags | booleans `(…, true, false)` · **SQL words** `NULLABLE`, `VOLATILE` | SQL words |

## Proposal

```map
FUNCTION sql:repeat(xsd:string, xsd:int) RETURNS xsd:string AS pg_catalog.repeat

FUNCTION ms:cosineGreedy(ms:spectrum, ms:spectrum, OPTIONAL xsd:float, xsd:float, xsd:float)
    RETURNS xsd:float AS pgms.cosine_greedy
```

| Written | `FunctionDefinition` |
| --- | --- |
| `sql:repeat` | function IRI |
| `(xsd:string, xsd:int)`, `RETURNS xsd:string` | argument and result classes, one column each ([Q27](q27-special-class-names.md)) |
| `OPTIONAL` | `requiredArgumentCount` |
| `NULLABLE` | `canBeNull` (default false) |
| `VOLATILE` | not deterministic (default deterministic) |
| `AS schema.fn` | the SQL function |

## Why

It reads like the SQL `CREATE FUNCTION` it wraps; `OPTIONAL` once matches the
engine's model (a count of mandatory leading arguments).

## Still open

`FUNCTION` also starts a generic IRI class body (Q5); no clash in the grammar,
but `SQL FUNCTION` there would read better.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9). Proposed: modelled on SQL's `CREATE FUNCTION`.
