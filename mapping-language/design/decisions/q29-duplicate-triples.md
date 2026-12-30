---
id: Q29
title: Duplicate triples
status: leaning
group: now
order: 12
topic: sources
depends: Q2, Q28
question: What if several rows give the same triple?
summary: The author writes `DISTINCT`; the loader warns where a triple may repeat without it and rejects a triple with a constant subject and object under a `SOURCE`.
origin: email, proposal
---

## Context

An RDF graph is a set, but the engine returns one solution per row unless the quad
mapping is distinct. Each triple of a target is a quad mapping of its own, so a source
with a key may still repeat a triple that does not use the key:

```map
MAPPING TARGET ex:person(id) ex:memberOf ex:dept(dept) .   # once per person: id is a key
               ex:dept(dept) a ex:Dept .                   # once per person of the department
SOURCE hr.people
```

`SELECT (COUNT(*) AS ?n) { ?d a ex:Dept }` then counts people.

## Options

| Option | For | Against |
| --- | --- | --- |
| Leave it to the author silently | nothing to do | wrong counts nobody notices |
| **`DISTINCT` by the author, a warning by the loader** | the cost is visible; the engine's behaviour as in production | a warning can be ignored |
| Distinct by default, `ALL` to opt out | no duplicates within one mapping | still no set: a triple from two mappings or two graphs comes twice; without a key over the columns the engine deduplicates and keeps joins it could drop |

## Proposal

| Case | Loader |
| --- | --- |
| `DISTINCT` | the engine's distinct flag for each quad mapping; it costs nothing where a key covers the columns |
| one table or view, no `DISTINCT`, no NOT NULL key within the columns of the subject, predicate and object | a warning naming the triple and the source; a key that needs a column of the graph does not count |
| a join whose result may repeat a triple | a warning; the author writes `$$ SELECT DISTINCT … $$`, as `DISTINCT` works per table only ([Q33](q33-joins-and-conditions.md)) |
| a triple whose subject and object hold no column, under a `SOURCE` | an error, whatever its graph and predicate ([rejected](../examples/rejected/constant-triple-with-source.map), [with a graph](../examples/rejected/constant-triple-in-mapped-graph.map)) |
| the same triple from two mappings, or from two graphs in the union | not detected; it is returned twice |

The last error holds even with `DISTINCT`. The engine removes duplicates over the
columns of the terms a query reads, and a query does not always read all four: the
default graph is the union ([Q28](q28-default-graph.md)), so it leaves out the graph, and
a negated property path leaves out the predicate. With `GRAPH ex:g(dept) { ex:a ex:p ex:b . }`
no column remains, and the triple is returned once per row. The graph's columns do not
count for the warning for the same reason.

What the author writes instead depends on when the triple holds:

| The triple holds | Written |
| --- | --- |
| always, e.g. a description of the dataset | a mapping without `SOURCE` ([Q26](q26-constant-mappings.md)), one for each graph |
| only when the table has a row, or in graphs known only from the rows | the subject or the object is a column of SQL |

```map
# ex:staff is a dataset only if there are some people
MAPPING TARGET rdfs:Resource@iri(s) a ex:Dataset .
SOURCE DISTINCT $$ SELECT 'http://example.org/staff'::varchar AS s
                   WHERE EXISTS (SELECT 1 FROM hr.people) $$
```

## Why

The production configurations use no distinct mapping, so a default would change their
plans; a warning makes the choice conscious.

The R2RML loader of Phase 1 does more, as R2RML asks for a set: it marks mappings distinct and
puts those that may give the same triple into one SQL `UNION` (`QuadSource`), so it removes
duplicates between mappings as well, except in a query with `FROM` and over tables with
inheritance. Such a `UNION` hides the tables from the optimiser, and this language is made to keep
them visible.

## Still open

I keep the explicit `DISTINCT` with a warning. Distinct by default would be closer to RDF, but not
a set either, and would need a measurement on IDSM first. The supervisor's call.

## History

- 2026-10-13 · Supervisor's e-mail: a quad mapping can request `distinct`; for a join it applies to each table.
- 2026-12-26 · Proposed after the review of the PR: warnings, and constant triples under a `SOURCE` rejected.
- 2026-12-26 · Proposed after the third review of the PR: the error covers every triple with a constant subject and object, and the graph's columns do not count as a key; reading the union repeated both. Phase 1 guards the same case, by giving the terms as columns of a distinct union (`QuadSource.canRegisterDirectly`).
- 2026-12-30 · Proposed after the fifth review of the PR: distinct by default is not “always a set”, and the R2RML loader does more than that; a constant triple that depends on the rows is told apart from one that always holds.
- 2026-12-30 · I decided to keep the explicit `DISTINCT` with a warning.
