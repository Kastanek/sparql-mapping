---
id: Q30
title: SQL types of columns
status: leaning
topic: terms
depends: D3, Q7
question: What if a column has another SQL type than its class expects?
summary: The loader casts where no value is lost (`text` to `varchar`, `int4` to `int8`); any other difference is a load error.
origin: proposal
---

## Context

Every class has fixed SQL types (`xsd:string` is `varchar`, `xsd:int` is `int4`,
`xsd:integer` is `numeric`), and the engine refuses a mapping whose column has any other
type, `text` for `varchar` included.

## Options

| Option | For | Against |
| --- | --- | --- |
| Exact types only | nothing hidden | every `text` column needs an expression |
| **Lossless casts by the loader** | ordinary tables just work | a cast column is not matched with keys and foreign keys |
| Any cast PostgreSQL has | nothing to write | cut or failing values at query time |

## Proposal

| Column | Class expects | Loader |
| --- | --- | --- |
| the same type | | the column |
| `text`, or a domain over the expected type | `varchar`, the expected type | `(c)::varchar`, `(c)::type` |
| `int2` → `int4` → `int8` → `numeric`; `float4` → `float8` | a type further right | `(c)::type` |
| anything else (`int8` for `xsd:int`, `char(n)`, an enum) | | a load error naming both types |

```map
ex:dept(dept) ex:size  xsd:long(size) ;                 # count(*) is int8
              ex:size2 xsd:int($$ size::int4 $$) .      # narrowed by the author (Q7)
```

- Types are compared by the catalog's names: `integer` is `int4`, `int4[]` is `_int4`.
- The parameters of an `IRI CLASS` are declared with the types of the columns, so no cast
  is needed there; a string parameter is `varchar`, as the engine's classes take no `text`.
- The columns of a join pair are not cast: they have the same type, or it is a load error
  ([Q2](q02-sources.md)).

## Why

An error the author sees at load is better than a value cut at query time, and a `text`
column is too common to need an expression each time. The cost of a cast is the engine's: an
expression column is not matched with keys, so a term joined often (an IRI) should be
declared with the column's own type.

## Still open

Text columns must also have a collation that orders by code points (`"C"`), which the
engine checks for tables and nobody checks for SQL sources.

## History

- 2026-12-26 · Proposed after the review of the PR: the design did not say it, and its own example mapped `count(*)` as `xsd:int`.
