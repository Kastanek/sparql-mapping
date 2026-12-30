---
id: Q13
title: Partially NULL terms
status: leaning
group: now
order: 10
topic: terms
depends: D3, Q3
question: What if only some columns of a multi-column term are NULL?
summary: Only the triples that use the incomplete term are dropped, as in R2RML.
origin: email, me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Let the engine build the IRI anyway | nothing to do | a partial tuple is another IRI than meant |
| Drop the whole row | simple | loses triples whose terms are complete |
| **Drop the triples using the incomplete term** | as R2RML does per term map | an `IS NOT NULL` per column |

## Proposal

```map
TARGET ex:person(id) ex:department ex:dept(site, code) ;
                     ex:name       xsd:string(name) .
```

If only `code` is NULL, the name triple stays and the department triple goes;
if `id` is NULL, both lose their subject. The same holds for a zone or a language tag read
from a column: a NULL one drops the triple and does not mean "no zone"
([Q6](q06-parametrised-literals.md)).

| Position | Who ensures it |
| --- | --- |
| subject, object | the engine: for every term a query matches, it adds `IS NOT NULL` for each nullable determining column (`PathTranslateVisitor.addPresenceConditions`) |
| graph, predicate | the loader: it adds `IS NOT NULL` for each nullable determining column, of single-column terms too, to a copy of the source's conditions (`Conditions.and`) |

A *determining* column is one without which the term does not exist. All columns are, unless the
class says otherwise (`ResourceClass.isOptionalColumn`), and then a NULL is a part of the value.
Of the classes a document can declare, only one in Java may say so
([Q25](q25-java-references.md)); a triple term and a literal subset take it over from their
parts.

The engine does not look at the graph when it reads the default graph
([Q28](q28-default-graph.md)), nor at the predicate of a negated property path.
Without the condition, `GRAPH ex:dept(dept) { … }` with a NULL `dept` would show the
triple in the default graph though it is in no named graph.

The engine's test relies on nullability, so a column of a `VIEW` wrongly listed in
`NOT NULL` breaks it ([Q32](q32-views.md)). A NOT NULL column gets no condition:
it would only hinder the optimiser.

## Why

All-NULL columns mean "unbound" to the engine. NULL in some of them has a meaning only where the
class gives it one, by an optional column; everywhere else R2RML users expect exactly this.

## History

- 2026-10-13 · Supervisor's e-mail: the engine tolerates NULL in some columns of an IRI, not in all (all NULL encodes unbound).
- 2026-12-05 · Proposed: no triple, as in R2RML.
- 2026-12-12 · I narrowed it: only the triples that use the incomplete term are dropped; the row's other triples stay.
- 2026-12-26 · Proposed after checking the engine (`VariableBinding.getNullWitness`): the `IS NOT NULL` conditions are required, each quad mapping gets its own conditions.
- 2026-12-26 · Proposed after the review of the PR, correcting the previous entry: the engine tests subjects and objects itself; the loader's conditions are needed for graphs and predicates, of one column too.
- 2026-12-30 · Proposed after the fifth review of the PR: the conditions are for determining columns only. A class may allow NULL in the others, as the supervisor's e-mail says, and a condition there would lose its triples.
