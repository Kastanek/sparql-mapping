---
id: Q7
title: Constants and expressions as arguments
status: leaning
group: now
order: 5
topic: terms
depends: D3
question: "Besides columns, may a mapped term take (1) a constant, (2) an SQL expression?"
summary: "Yes to both, typed by the class: `ontology:resource(7, chebi)`, `xsd:string($$ coalesce(a, b) $$)`."
origin: google-doc, proposal
---

## Context

Two questions that can be answered each on its own. The Google Doc leans towards columns only. The
counts are from `IdsmConfiguration`, the main one of the production configurations, converted into
the language ([coverage](../coverage.md)).

| | 1. Constants | 2. Expressions |
| --- | --- | --- |
| Looks like | `ontology:resource(7, chebi)` | `xsd:string($$ coalesce(pref_name, chembl_id) $$)` |
| Production | 78 times in mappings, always in `ontology:resource`; 5 times in results of procedures | 73 times, always in a literal class |
| Without it | the source becomes SQL; a procedure has no source to put the constant in | the source becomes SQL |

## Options

| Option | For | Against |
| --- | --- | --- |
| Columns only (the Google Doc leans here) | arguments are names, nothing else | the source becomes SQL, a virtual table without the catalog's facts; a procedure result cannot be written |
| Constants only | covers procedures | computed columns still need SQL |
| **Constants and expressions** | the source stays a table | an SQL snippet inside a target |

## Proposal

### 1. Constants

```map
ontology:resource(7, chebi) rdfs:subClassOf chebi:restriction(id) .
```

- `7`, `1.5e0`, `'x'`, `true`, `int2 '7'`: a `ValueColumn` of the type the class has at that
  position. A constant that is no value of it, or is typed otherwise, is a load error
  ([rejected](../examples/rejected/constant-of-another-type.map)).
- It may stand in the result of a procedure as well ([Q21](q21-procedures.md)).
- A fixed zone or language tag stays a selector: `xsd:date@Z(born)`
  ([Q6](q06-parametrised-literals.md)).

The engine compares two constants by their text, not by their value (`Condition`,
`Column.equals`), and writes the constants of a query in a form of its own. With
`xsd:decimal(1)` given to it as `'1'`, a query for `1.0` would silently find nothing. The loader
therefore writes a constant as the engine would:

| SQL type at the position | Form |
| --- | --- |
| `int2`, `int4`, `int8` | no `+`, no leading zeros: `07` is `7` |
| `bool` | `true` or `false`: `TRUE` is `true` |
| `varchar` | as it is; a language tag in lower case ([Q6](q06-parametrised-literals.md)) |
| `numeric`, `float4`, `float8` of a literal class | what the class's `toColumns` gives: `xsd:decimal(1)` is `'1.0'`, `xsd:double(0.5)` is `'5.0E-1'` |
| any other | an expression, `('…')::type`, which the engine does not compare by text; in the result of a procedure, which takes none, a load error |

The constants of a `WHERE` have a rule of their own ([Q33](q33-joins-and-conditions.md)).

### 2. Expressions

```map
chembl:compound(id) rdfs:label xsd:string($$ coalesce(pref_name, chembl_id) $$) .
```

- `$$ expression $$` is an `ExpressionColumn`, written `(expression)::type` with the type the
  class has at that position.
- An expression names the columns of a single-table source. In a join it is a load
  error in v1 ([rejected](../examples/rejected/expression-in-join.map)): the engine
  evaluates an expression inside the access to one table, and nothing in the document says
  which one. The loader cannot tell either, since it does not parse SQL.
- It names the columns without an alias or a table, `upper(name)` and not `upper(p.name)`: the
  engine reads the table under its own name and knows nothing of the alias in `SOURCE`. The loader
  lets PostgreSQL parse the expression, so this is a load error
  ([rejected](../examples/rejected/expression-with-alias.map)) and not an error in every query.
- For one row it has the same value throughout a query. The engine writes it out at each use, in the
  test for NULL and in the result, so `random()` could pass the test and be NULL in the result;
  `now()` is fine. The loader cannot see it, so this is up to the author.
- In the result of a procedure it is a load error
  ([rejected](../examples/rejected/expression-in-result.map)): the engine takes only fields and
  constants there.
- What the loader itself adds works in a join, as it knows the table: casts and collations
  ([Q30](q30-column-types.md)), and the conditions of a lookup, `ENUM` and `IN`
  ([Q34](q34-values-without-a-term.md)).

## Why

- **Constants.** The Google Doc allows forbidding them because "such a constant can always be part
  of the source select". That holds for mappings, at a price, but not for
  procedures, which have no source: the integrated SACHEM procedures return
  `ontology:resource('7'::smallint, chebi)`.
- **Expressions.** Without them these tables would become SQL and lose their keys,
  statistics and the foreign keys pointing at them. An expression keeps the table but is not free:
  the engine does not match it with keys and foreign keys, so a join on that term is not
  simplified.

## Still open

1. Constants: against the Google Doc's leaning. The supervisor's call.
2. Expressions: the same, and independent of the first.

An expression in a join, with the alias in front: `xsd:string(p.$$ upper(name) $$)`. The
engine could take it, with the columns inside unqualified; left out of v1 until an input
needs it.

## History

- 2026-12-05 · Google Doc, p. 3: `xsd:date(d, '0'::int4)` can be forbidden, “such a constant can always be part of the source select”. The proposal followed it.
- 2026-12-26 · Proposed after the review of the PR, against the Google Doc's leaning: constants and expressions allowed, since procedure results and many production tables need them.
- 2026-12-26 · Proposed after the third review of the PR: the reason for no expression in a join corrected. The engine can take one; the syntax does not name its table.
- 2026-12-26 · Proposed after the fourth review of the PR: the form of a constant. The engine takes `'1'` and `'1.0'` for two values, so a query lost rows. A number with an exponent is a constant too, as in SQL.
- 2026-12-30 · Arranged after the fifth review of the PR as two questions, each with its counts. What is proposed has not changed.
- 2026-12-30 · Proposed after the sixth review of the PR: an expression names its columns without an alias, and has one value per row during a query. The design said neither.
