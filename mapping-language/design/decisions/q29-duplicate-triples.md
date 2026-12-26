---
id: Q29
title: Duplicate triples
status: leaning
topic: sources
depends: Q2, Q26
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
| Distinct by default, `ALL` to opt out | always a set; what the R2RML loader does | without a key over the columns the engine deduplicates and keeps joins it could drop |

## Proposal

| Case | Loader |
| --- | --- |
| `DISTINCT` | the engine's distinct flag for each quad mapping; it costs nothing where a key covers the columns |
| one table or view, no `DISTINCT`, no NOT NULL key within the columns of the subject, predicate and object | a warning naming the triple and the source; a key that needs a column of the graph does not count |
| a join whose result may repeat a triple | a warning; the author writes `$$ SELECT DISTINCT … $$`, as `DISTINCT` works per table only ([Q2](q02-sources.md)) |
| a triple whose subject and object hold no column, under a `SOURCE` | an error, whatever its graph and predicate ([rejected](../examples/rejected/constant-triple-with-source.map), [with a graph](../examples/rejected/constant-triple-in-mapped-graph.map)) |
| the same triple from two mappings, or from two graphs in the union | not detected; it is returned twice |

The last error holds even with `DISTINCT`. The engine removes duplicates over the
columns of the terms a query reads, and a query does not always read all four: the
default graph is the union ([Q28](q28-default-graph.md)), so it leaves out the graph, and
a negated property path leaves out the predicate. With `GRAPH ex:g(dept) { ex:a ex:p ex:b . }`
no column remains, and the triple is returned once per row. The graph's columns do not
count for the warning for the same reason.

Instead, the author writes a triple of constants in a mapping without `SOURCE`
([Q26](q26-constant-mappings.md)), one for each graph if the graphs are known. Otherwise a
`SOURCE DISTINCT $$ … $$` gives the subject or the object as a column, through a class.

## Why

The production configurations use no distinct mapping, so a default would change their
plans; a warning makes the choice conscious.

## Still open

Whether distinct should be the default, as RDF semantics suggests. The supervisor's
call; it needs a measurement on IDSM.

## History

- 2026-10-13 · Supervisor's e-mail: a quad mapping can request `distinct`; for a join it applies to each table.
- 2026-12-26 · Proposed after the review of the PR: warnings, and constant triples under a `SOURCE` rejected.
- 2026-12-26 · Proposed after the third review of the PR: the error covers every triple with a constant subject and object, and the graph's columns do not count as a key; reading the union repeated both. Phase 1 guards the same case, by giving the terms as columns of a distinct union (`QuadSource.canRegisterDirectly`).
