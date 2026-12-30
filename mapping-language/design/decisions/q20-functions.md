---
id: Q20
title: Extension functions
status: leaning
group: second
topic: extensions
depends: Q6, Q9, Q14, Q27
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
| `(xsd:string, xsd:int)`, `RETURNS xsd:string` | argument and result classes, one column each ([Q6](q06-parametrised-literals.md), [Q27](q27-special-class-names.md)) |
| `OPTIONAL` | `requiredArgumentCount` |
| `NULLABLE` | `canBeNull` (default false) |
| `VOLATILE` | not deterministic (default deterministic) |
| `AS schema.fn` | the SQL function |

What the SQL function has to keep:

- **No NULL without `NULLABLE`.** Leaving `NULLABLE` out promises that the function returns no NULL
  for arguments that are not NULL. The engine relies on it and leaves out its tests for NULL, so
  a broken promise gives a wrong result, not an error. The catalog does not say whether a
  function keeps it, so the loader cannot check it.
- **`STRICT`.** The engine passes an argument that has no value of its class as NULL and expects NULL
  back, which SPARQL then takes for an error. A function that is not `STRICT` may return a value
  for a wrong argument. The loader reads `proisstrict` from the catalog and warns.

## Why

It reads like the SQL `CREATE FUNCTION` it wraps; `OPTIONAL` once matches the
engine's model (a count of mandatory leading arguments).

`NULLABLE` is written rather than `NOT NULL`, the opposite of a `VIEW` ([Q32](q32-views.md)), as
a function that returns NULL for given arguments is the exception.

## Still open

`FUNCTION` also starts a generic IRI class body (Q5); no clash in the grammar,
but `SQL FUNCTION` there would read better.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9). Proposed: modelled on SQL's `CREATE FUNCTION`.
- 2026-12-26 · Proposed after the fourth review of the PR: what the SQL function has to keep, a warning when it is not `STRICT`.
