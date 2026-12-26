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
    range:step xsd:decimal = "1.0"^^xsd:decimal      # a default
)
RETURNS xsd:decimal(value)                         # the single unnamed result
AS example.range_table

PROCEDURE sachem:scoredSubstructureSearch(       # abridged: production has 13 parameters
    FIXED             xsd:string        = "pubchem",              # not settable by a query
    sachem:query      xsd:string,
    sachem:searchMode sachem:searchMode = sachem:substructureSearch,
    # … the other modes, sachem:topn …
    FIXED             xsd:boolean       = false,                  # production's #sort
    sachem:internalMatchingLimit xsd:integer = 0
)
RETURNS (
    sachem:compound pubchem:compound(compound) | chembl:compound(chembl_id),
    sachem:score    xsd:double(score)
)
VOLATILE
AS sachem.substructure_search_stub

PROCEDURE fulltext:bioassaySearch(fulltext:query xsd:string)
RETURNS pubchem:bioassay                           # the function returns the value itself
AS pubchem.bioassay
```

| Result | Meaning |
| --- | --- |
| `class` | the SQL function returns the value (`setof integer`), not a row; one unnamed result of a one-column class |
| `class(field, …)` | fields of the result row |
| `ontology:resource(7, chebi)` | a constant among the fields ([Q7](q07-constant-arguments.md)) |
| `a(x) \| b(y)` | one of several classes, each class once |

Parameters keep the SQL function's argument order, all of them listed: the
loader calls the SQL function with one argument per parameter. `FIXED` may
stand at any place (production's SACHEM procedures have two, `#index` first
and `#sort` near the end). `SPECIALIZED BY JAVA "…"` sets a
`ProcedureSpecializer` ([Q25](q25-java-references.md)).

A default is a term of the parameter's class, written exactly: the loader does
not convert it. A bare `1` is an `xsd:integer`, so a decimal default is
`"1.0"^^xsd:decimal`; a default of another class is a load error.
The form is the canonical one, since the engine's classes hold no other: `"1"` is a
valid `xsd:decimal`, but not of the class `xsd:decimal`.

## Why

`class(fields)` is already how the language says "these columns are this
term", here over the result row; the same reading for mappings and results.

## Still open

- `FIXED` gets a generated name no query can write; an unnamed parameter in the
  engine would be cleaner. The supervisor's call.
- Whether the loader should convert a default to the parameter's class instead
  (`1` to `"1.0"^^xsd:decimal`), as a convenience.

## History

- 2026-12-12 · I set the goal to cover the procedures of `r2r-mapping-example` (Q9). Proposed: `PROCEDURE … RETURNS`; `FIXED` from production's SACHEM `#index`.
- 2026-12-26 · Proposed after comparing with production's SACHEM: every parameter listed, `FIXED` at any place (`#sort`), defaults written exactly in the parameter's class.
- 2026-12-26 · Proposed after the review of the PR: a bare class for a function that returns a value, constants among the fields; production uses both.
- 2026-12-26 · Proposed after the second review of the PR: `"1.0"` as the decimal default; the engine's class does not accept `"1"`.
