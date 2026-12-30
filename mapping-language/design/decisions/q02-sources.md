---
id: Q2
title: What a source is
status: leaning
group: now
order: 4
topic: sources
depends: D1
question: How is the source of a mapping written, and what does it become in the engine?
summary: "A table is named, in a small syntax of our own; any other SQL stands in `$$ … $$` and is a virtual table. No SQL parser."
origin: google-doc, email, me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Only SQL, every source a virtual table | simplest | the optimiser loses keys, foreign keys and nullability on large tables |
| Parse SQL, recognise simple shapes as tables | the author writes plain SQL | an SQL parser; a small edit silently loses the optimisation |
| **A small source syntax, SQL as the fallback** | what stays a table is visible; no SQL parser | two ways to write a source |

## Proposal

```map
MAPPING TARGET ex:person(id) a ex:Person .
SOURCE hr.people                                                      # a table

MAPPING TARGET ex:dept(dept) ex:size xsd:long(n) .
SOURCE $$ SELECT dept, count(*) AS n FROM hr.people GROUP BY dept $$  # any SQL
```

| Written | Engine |
| --- | --- |
| `SOURCE hr.people` | `DatabaseTable`, facts from the catalog |
| … with `JOIN` and `WHERE` | still tables, as far as the engine can use them ([Q33](q33-joins-and-conditions.md)) |
| `SOURCE $$ any SQL $$` | `VirtualTable` without keys, every column nullable |
| `SOURCE v`, a `VIEW` | `VirtualTable` with declared facts ([Q32](q32-views.md)) |
| `SOURCE DISTINCT hr.people` | distinct quad mapping ([Q29](q29-duplicate-triples.md)) |

A name with a schema is a table of the database, a name without one is a `VIEW`: the
engine takes no table without its schema, and the loader does not search the `search_path`
([rejected](../examples/rejected/table-without-schema.map)).

A table without an alias is qualified by its own name, as in SQL: a column of `hr.people` is
`people.id`. Two tables of one name in a join need an alias.

## Why

- The Google Doc writes the source as an SQL `SELECT`. This departs from it: every
  source would be a virtual table, or the loader would need an SQL parser. SQL is still
  there, in `$$ … $$`.
- Exactly what the engine can use with full facts gets a syntax; everything else
  is SQL, and the reader sees which is which.
- A parser of SQL would run into the same limits, as they are the engine's. A `SELECT` outside
  them would then silently become a virtual table and its queries slow. Here it is an error, and
  the author who still wants it writes `$$ SQL $$`, knowing the price.

## Still open

The departure from the Google Doc's `source SELECT …` is the supervisor's to approve.

## History

- 2026-12-05 · Google Doc, p. 1: the source is an SQL `SELECT`.
- 2026-10-13 · Supervisor's e-mail: `rr:sqlQuery` can become a virtual table; `distinct` is complete for one table, per table for a join.
- 2026-12-05 · Proposed: recognise simple SQL shapes as tables, the rest a virtual table.
- 2026-12-12 · Proposed: no SQL parser; a small source syntax, `$$ SQL $$` as the fallback.
- 2026-12-12 · I asked: how does `WHERE p.active = 1 OR d.public = 1` split over the tables of a join?
- 2026-12-12 · I decided, after comparing the options: restricted table/join syntax, SQL as the fallback, explicit virtual-table metadata, no SQL parser. Proposed from it: `VIEW … KEY / NOT NULL / FOREIGN KEY / MATERIALIZED`, one table per conjunct, no `DISTINCT` with `JOIN`.
- 2026-12-26 · Proposed after checking `VirtualTableDefinition`: columns nullable unless listed in `NOT NULL`, what `MATERIALIZED` does, `USES` to `addDependency`; an OR across tables is not supported in v1, though the engine could take it as two mappings.
- 2026-12-26 · Proposed after the review of the PR: joins form a tree, equal types of join columns, a triple term from one table.
- 2026-12-26 · Proposed after the second review of the PR: `DISTINCT` names no table or column unless quoted (`SOURCE DISTINCT t JOIN u` parsed as a table `distinct` with the alias `t`).
- 2026-12-26 · Third review of the PR: the departure from the Google Doc was not marked as one.
- 2026-12-26 · Proposed after the fourth review of the PR: how a constant of `WHERE` is given to the engine; a name without a schema is a view.
- 2026-12-26 · I asked whether parsed SQL would have the same limits. Added to *Why*: it would, only hidden.
- 2026-12-29 · I asked how the engine handles `LIKE` and how the language does. Proposed after trying it on `next`: an SQL expression in `WHERE`.
- 2026-12-30 · Proposed after the fifth review of the PR: the words of SQL's other joins are no aliases (`LEFT JOIN` was read as an inner join), a table without an alias is qualified by its own name, no comparison of a column with itself.
- 2026-12-30 · Split after the fifth review of the PR, as one comment could not settle all of it: `VIEW` is now Q32, joins and conditions are Q33. What was proposed has not changed.
