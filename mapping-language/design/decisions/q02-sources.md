---
id: Q2
title: What a source becomes
status: leaning
topic: sources
depends: D1
question: What does `SOURCE` become in the engine, and how is it written?
summary: "Tables, joins and conditions in a small syntax of our own, with SQL expressions in `WHERE`; other SQL is a virtual table, with facts when declared by `VIEW`. No SQL parser."
origin: google-doc, email, me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Only SQL, every source a virtual table | simplest | the optimiser loses keys, foreign keys and nullability on large tables |
| Parse SQL, recognise simple shapes as tables | the author writes plain SQL | an SQL parser; a small edit silently loses the optimisation |
| **A small source syntax, SQL as the fallback** | what stays a table is visible; no SQL parser | two ways to write a source |

## Proposal

| Written | Engine |
| --- | --- |
| `SOURCE hr.people` | `DatabaseTable`, facts from the catalog |
| `SOURCE hr.people WHERE kind = 'A' OR boss IS NULL` | `DatabaseTable` + `Conditions` |
| `SOURCE hr.people WHERE $$ name LIKE 'A%' $$` | `DatabaseTable` + an `ExpressionColumn` equal to `true` |
| `SOURCE hr.people p JOIN hr.depts d ON p.dept = d.code` | `JoinTableQuadMapping` |
| `SOURCE $$ any SQL $$` | `VirtualTable` |
| `VIEW v AS $$ … $$ KEY (…) …`, then `SOURCE v` | `VirtualTable` with declared facts |
| `SOURCE DISTINCT hr.people` | distinct quad mapping ([Q29](q29-duplicate-triples.md)) |

```map
VIEW active_people AS $$ SELECT … FROM hr.people p JOIN hr.logins l … $$
    KEY (id)
    NOT NULL (id, name)
    FOREIGN KEY (dept) REFERENCES hr.depts (code)
    MATERIALIZED

MAPPING
TARGET ex:project(p.dept, p.no) ex:lead ex:person(m.id) .
SOURCE hr.projects p JOIN hr.people m ON p.lead = m.id
WHERE p.active = 1 AND (m.kind = 'E' OR m.kind = 'C')
```

A name with a schema is a table of the database, a name without one is a `VIEW`: the
engine takes no table without its schema, and the loader does not search the `search_path`
([rejected](../examples/rejected/table-without-schema.map)). A view is declared once
and known in all files ([Q10](q10-files-and-imports.md)).

A table without an alias is qualified by its own name, as in SQL: a column of `hr.people` is
`people.id`. Two tables of one name in a join need an alias.

What the loader declares for SQL (`VirtualTableDefinition`):

| Written | Declared |
| --- | --- |
| every column of the query | `addColumn`, type from the query's metadata |
| a column not listed in `NOT NULL` | `addNullableColumn` as well |
| `KEY (…)`, `FOREIGN KEY … REFERENCES …` | the key, the foreign key |
| `MATERIALIZED` | `setInlined(false)` |

A column is nullable unless `NOT NULL` lists it, so a bare `SOURCE $$ … $$` has
only nullable columns. The engine's default is the opposite (a column not
declared nullable is NOT NULL), and the optimiser trusts it: a column wrongly
taken for NOT NULL loses its `IS NOT NULL` checks, and a row with NULL there
gives a wrong result instead of none.

`MATERIALIZED` only drops `NOT MATERIALIZED` from the engine's CTE: PostgreSQL
then still inlines a CTE that a query reads once, and materialises one it reads
at several places.

A constant in `WHERE` has the type of the column it is compared with. For `int2`, `int4`,
`int8`, `bool` and `varchar` the loader writes it in the engine's form
([Q7](q07-constant-arguments.md)); of any other type it gives the engine an expression,
`price = ('1')::numeric`. The engine compares constants by their text, and one `numeric` column may
be an `xsd:decimal` (`1.0`) as well as an `xsd:integer` (`1`), so no form is right for both:
with `WHERE price = 1` a query for `1.0` would give `price = '1' AND price = '1.0'`, which the
engine takes for a contradiction, and the row would silently disappear.

An expression in `WHERE` is for a condition the engine has no form for: `LIKE`, `<`, a function.
It may stand wherever a comparison may, `kind = 'A' AND $$ born <= date '2000-01-01' $$`.

- The loader adds `(expression) = true`, as production does by hand (`pubchem/Concept.java`), so
  NULL does not satisfy it, as in SQL.
- The table keeps its keys, but the engine does not understand the condition: it does not see
  that two expressions exclude each other. What `=`, `!=` and `IS NULL` can say is better
  written with them.
- The expression has to be `bool`
  ([rejected](../examples/rejected/condition-expression-not-boolean.map)) and the source one table
  or view ([rejected](../examples/rejected/condition-expression-in-join.map)), as for an
  expression in a term ([Q7](q07-constant-arguments.md)).

Tried on the engine's `next` (`4e6e749f`) with the condition of `Concept.java`: 8 queries gave the
same rows for the expression, for `SOURCE $$ … $$` and for a `VIEW` with its key. A query for the
label and the condition of one row read the table once with the expression, and joined the view
with the table in the other two.

A column compared with itself, `boss = boss`, is a load error
([rejected](../examples/rejected/column-equals-itself.map)). SQL leaves out the rows with NULL, but
the engine takes the comparison for always true (`Condition.addAreEqual`) and keeps them. The
author writes `boss IS NOT NULL`.

Rules for joins, from what the engine can do:

- Only `JOIN … ON`, the inner join. The words of SQL's other joins (`LEFT`, `RIGHT`, `FULL`, `INNER`,
  `OUTER`, `CROSS`, `NATURAL`) are no aliases, so `hr.people LEFT JOIN hr.depts` is a syntax error
  ([invalid](../examples/invalid/left-join.map)) and not an inner join with a table called
  `left`. An outer join is written as SQL.
- No `DISTINCT` with a join: the engine removes duplicates per table only
  ([Q29](q29-duplicate-triples.md), [invalid](../examples/invalid/distinct-join.map)). So
  that it is not read as the name of a table, a table called `distinct` is quoted, as in SQL.
- The joins form a tree: the pairs of one `ON` join the new table to one earlier
  table ([rejected](../examples/rejected/join-cycle.map)). A condition closing a
  cycle needs SQL.
- Both columns of a pair have the same SQL type; otherwise a load error, since the
  engine compares them as they are
  ([rejected](../examples/rejected/join-of-different-types.map)).
- A triple term takes all its columns from one table, as a mapped term does: it is
  one position of the quad
  ([rejected](../examples/rejected/triple-term-across-join.map)).
- Each conjunct of `WHERE` names the columns of one table: the conditions of a
  join are given per table. `p.a = 1 OR d.b = 1` could be written as two quad
  mappings with disjoint conditions (`p.a = 1`, and `d.b = 1` with
  `p.a != 1 OR p.a IS NULL`); v1 does not split it
  ([rejected](../examples/rejected/join-or-across-tables.map)).
- A mapped term takes its columns from one table
  ([rejected](../examples/rejected/term-across-join.map)).

## Why

- The Google Doc writes the source as an SQL `SELECT`. This departs from it: every
  source would be a virtual table, or the loader would need an SQL parser. SQL is still
  there, in `$$ … $$`.
- Exactly what the engine can use with full facts gets a syntax; everything else
  is SQL, and the reader sees which is which.
- An expression in `WHERE` costs one alternative in the grammar, and one unusual condition no
  longer turns the whole table into SQL.
- The rules for joins are limits of the engine, not of this syntax: a parser of SQL would run
  into the same ones. A `SELECT` outside them would then silently become a virtual table and its
  queries slow. Here it is an error, and the author who still wants it writes `$$ SQL $$` or a
  `VIEW` with its keys, knowing the price.
- `VIEW` gives SQL the facts a table would have, once, so other views can refer
  to it; a column's type comes from the query's metadata, as in Phase 1.
- Spelling: `<>` lexes as TriG's empty IRI and `'2'::int4` as a prefixed name,
  so the language writes `!=` and `int4 '2'`.

## Still open

- The departure from the Google Doc's `source SELECT …` is the supervisor's to approve.
- A view reading another view needs the dependency declared (`USES (v)`, to
  `VirtualTableDefinition.addDependency`), since nothing parses the SQL.
- Whether `MATERIALIZED` should rather be called `NOT INLINED`, since it is a
  hint PostgreSQL may overrule.
- `addUnjoinableColumns` has no syntax; no input uses it.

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
