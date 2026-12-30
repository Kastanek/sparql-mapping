---
id: Q30
title: SQL types of columns
status: leaning
group: second
topic: terms
depends: D3, Q7, Q34
question: What if a column has another SQL type than its class expects?
summary: The loader casts where no value is lost (`text` to `varchar`, `int4` to `int8`); any other difference is a load error. Strings are read in a collation that orders by code points.
origin: me, proposal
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
| anything else (`int8` for `xsd:int`, `char(n)`, an enum) | | a load error naming both types ([rejected](../examples/rejected/narrowing-cast.map)) |

```map
ex:dept(dept) ex:size  xsd:long(size) ;                 # count(*) is int8
              ex:size2 xsd:int($$ size::int4 $$) .      # narrowed by the author (Q7)
```

- The same type does not mean a valid value. `numeric` is the type of `xsd:integer` and of
  `xsd:decimal`, and neither the loader nor the engine looks at the values, so `xsd:integer(price)`
  loads even if the column holds 1.5 ([Q34](q34-values-without-a-term.md)). The author picks the
  class by what the column holds.
- Types are compared by the catalog's names: `integer` is `int4`, `int4[]` is `_int4`.
- A cast or collated column stays NOT NULL when the column is: the loader tells the engine
  (`ExpressionColumn`), which otherwise takes every expression for nullable and adds needless
  `IS NOT NULL` tests.
- The parameters of an `IRI CLASS` are declared with the types of the columns, so no cast
  is needed there; a string parameter is `varchar`, as the engine's classes take no `text`.
- The columns of a join pair are not cast: they have the same type, or it is a load error
  ([Q33](q33-joins-and-conditions.md)).

### Collation

SPARQL compares strings by code points. The engine relies on the columns for it: it
refuses a table column with another collation, but does not check an expression, and a
cast is one. A `text` column in `en_US` would load, and `FILTER(?name < "b")` would
silently compare by the locale. So the loader gives the collation itself, wherever a
character value is used in a term:

| Value | Loader |
| --- | --- |
| a table column whose collation orders by code points, by the catalog | the column, or its cast, as above |
| any other table column | `((c)::varchar COLLATE "C")` |
| a column of a `VIEW` or of `$$ SQL $$` | the same: its collation is not known |
| an expression ([Q7](q07-constant-arguments.md)) | the same: `((expression)::varchar COLLATE "C")` |

- Phase 1 does the same (`R2RMLSql.codePointCollated`).
- The columns of a join pair and of `WHERE` keep their collation: `=` and `!=` do not
  need the order.
- The engine looks for a refused collation by the column's name in every table of a join,
  so there a column is wrapped also when another table has a refused one of its name.

## Why

An error the author sees at load is better than a value cut at query time, and a `text`
column is too common to need an expression each time. The cost of a cast is the engine's: an
expression column is not matched with keys, so a term joined often (an IRI) should be
declared with the column's own type.

`COLLATE "C"` costs the same, and PostgreSQL cannot use an index in another collation for
it. Right results come first; a table whose strings are looked up often should have its
columns in `"C"`, which needs no wrapping.

## Still open

Whether the loader should cast `char(n)` to `varchar` too. Production has 5 such mappings, all in
PubChem (`inchikey char(27)`, `pdblink char(4)`). Four can use an expression; the fifth is over a
join, which takes none ([Q7](q07-constant-arguments.md)), so its whole source would have to be
SQL. Proposed: yes. The cast drops only trailing spaces, which PostgreSQL does not count as part
of a `char(n)` value.

A string column of a `VIEW` is always wrapped, so a `KEY` or `FOREIGN KEY` over it does not
help the terms. Asking PostgreSQL for the collations of the query's columns would avoid it
where they order by code points already.

## History

- 2026-12-26 · Proposed after the review of the PR: the design did not say it, and its own example mapped `count(*)` as `xsd:int`.
- 2026-12-26 · Proposed after the third review of the PR: the loader sets `COLLATE "C"`. This was an open point that wrongly said the engine checks tables; it does not check a cast column.
- 2026-12-26 · Proposed after the fourth review of the PR: a cast keeps NOT NULL.
- 2026-12-29 · I asked whether the language covers all production mappings. Proposed after converting them: a cast of `char(n)`; left open, the rule above still refuses it.
- 2026-12-30 · Proposed after the fifth review of the PR: equal SQL types do not make a value valid.
- 2026-12-30 · What a value outside its datatype does is now in Q34, after the fifth review of the PR.
