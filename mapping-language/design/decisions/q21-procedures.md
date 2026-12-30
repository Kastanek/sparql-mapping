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
| `a(x) \| b(y)` | one of several classes, each class once, each with at least one field ([rejected](../examples/rejected/alternative-without-field.map)) |

The fields say which alternative a row holds: the one whose fields are not NULL. So an
alternative of constants alone would be there in every row, and the SQL function fills the
fields of at most one alternative; of two the engine takes one and says nothing. A row may fill
none: that result is then empty, the other results of the row stay.

Parameters keep the SQL function's argument order, all of them listed: the
loader calls the SQL function with one argument per parameter. `FIXED` may
stand at any place (production's SACHEM procedures have two, `#index` first
and `#sort` near the end). `SPECIALIZED BY JAVA "…"` sets a
`ProcedureSpecializer` ([Q25](q25-java-references.md)).

`VOLATILE` before `AS` says that two calls with the same arguments may differ
(`setDeterministic(false)`): the engine then calls the procedure once for every solution and
shares no call. The loader does not take it from the catalog, where a PL/pgSQL function is
volatile unless declared otherwise. Production has no such procedure.

A default, a `FIXED` one too, is any term the engine takes a value of the parameter's class
from: `1`, `"1"^^xsd:decimal` and `"1.0"^^xsd:decimal` all do for `xsd:decimal`, since the engine
converts a default as it converts an argument written in a query. A default it takes no value
from (`"x"` for `xsd:decimal`) would leave every call that omits the parameter without a
solution, so it is a load error
([rejected](../examples/rejected/default-of-another-class.map)).

## Why

`class(fields)` is already how the language says "these columns are this
term", here over the result row; the same reading for mappings and results.

## Still open

- `FIXED` gets a generated name no query can write; an unnamed parameter in the
  engine would be cleaner. The supervisor's call.
- A result value its class has no IRI for: one missing from a lookup or an `ENUM` leaves the
  result unbound, one outside `IN` gives an IRI no query can ask for. The loader can add a
  condition to a mapping, not to a result, so the SQL function must not return such a value,
  unless the engine leaves it out itself ([Q4](q04-placeholder-syntax.md)).
- An empty result. The engine returns the variable unbound, but takes the result of a procedure
  for always bound (`canBeNull` is false in `SqlProcedureCall`). Tried on `4e6e749f`: `BOUND(?r)` is
  true, `COUNT(?r)` counts the row, and `COALESCE(?r, …)` gives no value. Either the engine learns
  that a result may be empty, or the language forbids it. The supervisor's call.

## History

- 2026-12-12 · I set the goal to cover the procedures of `r2r-mapping-example` (Q9). Proposed: `PROCEDURE … RETURNS`; `FIXED` from production's SACHEM `#index`.
- 2026-12-26 · Proposed after comparing with production's SACHEM: every parameter listed, `FIXED` at any place (`#sort`), defaults written exactly in the parameter's class.
- 2026-12-26 · Proposed after the review of the PR: a bare class for a function that returns a value, constants among the fields; production uses both.
- 2026-12-26 · Proposed after the second review of the PR: `"1.0"` as the decimal default; the engine's class does not accept `"1"`.
- 2026-12-26 · Proposed after the fourth review of the PR, correcting the previous step: the engine converts a default (its test `nonCanonicalDefault`), so any form it converts is allowed. The old rule refused `"1"^^xsd:decimal` of `r2r-mapping-example`. `VOLATILE` explained, and removed from the SACHEM example, whose function is immutable.
- 2026-12-27 · Proposed from my question at Q4: result values without an IRI named as open; tried with a lookup, an `ENUM` and an `IN` class.
- 2026-12-30 · Proposed after the fifth review of the PR: each alternative has a field, a row fills at most one of them, and an empty result is allowed. Tried on the engine: it takes an empty result for bound, left open.
