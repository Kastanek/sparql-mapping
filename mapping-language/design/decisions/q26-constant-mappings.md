---
id: Q26
title: Mappings without a source
status: leaning
topic: sources
depends: D1, Q2
question: How is a quad of constants mapped, which needs no table?
summary: "`SOURCE` may be left out when the target maps no column."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| A dummy source (`SOURCE $$ SELECT 1 $$`) | no rule | noise; a virtual table for nothing |
| **No `SOURCE`** | says what it is | the loader must check no column is mapped |

## Proposal

```map
MAPPING
TARGET <http://example.com/iri/const> <http://example.com/iri/const> "1.0"^^xsd:double .
```

A mapped term of constants (`ontology:resource(7, 5)`) maps no column either; a column
without a `SOURCE` is a load error
([rejected](../examples/rejected/column-without-source.map)). So is an expression,
`xsd:dateTime@Z($$ now() $$)`, since the engine evaluates one while it reads a table: it goes
into the source, `SOURCE $$ SELECT now() AS t $$`
([rejected](../examples/rejected/expression-without-source.map)).

A constant has to be a value of its class. Where the class keeps its values in a table, the
loader would add a condition to the mapping ([Q4](q04-placeholder-syntax.md),
[Q5](q05-other-iri-classes.md)), but without a `SOURCE` the engine has no table to put it on:

| Class of the constant | Loader |
| --- | --- |
| a lookup, `{id->t(a,b)}` | a load error ([rejected](../examples/rejected/lookup-constant-without-source.map)); the author writes the IRI itself |
| `IN t(c)` | the same ([rejected](../examples/rejected/list-constant-without-source.map)) |
| `ENUM` | the loader looks among the entries itself; a value that is not there is a load error ([rejected](../examples/rejected/enum-constant-not-listed.map)) |

Tried on `4e6e749f`: a constant that the table of a lookup does not have gives a solution with the
object unbound.

A triple of constants that always holds belongs here, also when it describes some table. Under a
`SOURCE` a triple with a constant subject and object is a load error; one that holds only when the
table has a row takes its subject or object from SQL ([Q29](q29-duplicate-triples.md)).

## Why

The engine has `addQuadMapping(graph, subject, predicate, object)` without a
table, used by `r2r-mapping-example` and by dataset descriptions in production.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9), which maps constant quads. Proposed: `SOURCE` may be left out.
- 2026-12-26 · Proposed after the review of the PR: a constant triple under a `SOURCE` is an error (Q29).
- 2026-12-26 · Proposed after the third review of the PR: “no column” instead of “no mapped term”, as the grammar says.
- 2026-12-26 · Proposed after the fourth review of the PR: no expression without a `SOURCE`, which no rule excluded.
- 2026-12-30 · Proposed after the fifth review of the PR: no constant of a class with a lookup or `IN` without a `SOURCE`, an `ENUM` is checked by the loader; which constant triples belong here and which need SQL.
