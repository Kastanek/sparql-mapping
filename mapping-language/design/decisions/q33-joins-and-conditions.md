---
id: Q33
title: Joins and conditions
status: leaning
group: second
split-from: Q2
topic: sources
depends: Q2, Q7
question: Which joins and conditions does a source of tables have?
summary: "`JOIN … ON` equal columns and `WHERE` with `=`, `!=`, `IS [NOT] NULL`; any other condition on one table is an SQL expression in `WHERE $$ … $$`."
origin: email, me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| No join and no condition, SQL for both | no syntax | the tables lose their keys for a simple `WHERE active = 1` |
| Only what the engine has a form for | the engine understands every condition | one `LIKE` turns the whole table into SQL |
| **The engine's forms, and an SQL expression in `WHERE`** | the table stays a table | the engine does not understand the expression |

## Proposal

```map
MAPPING
TARGET ex:project(p.dept, p.no) ex:lead ex:person(m.id) .
SOURCE hr.projects p JOIN hr.people m ON p.lead = m.id
WHERE p.active = 1 AND (m.kind = 'E' OR m.kind = 'C')
```

| Written | Engine |
| --- | --- |
| `hr.people p JOIN hr.depts d ON p.dept = d.code` | `JoinTableQuadMapping` |
| `WHERE kind = 'A' OR boss IS NULL` | `Conditions` |
| `WHERE $$ name LIKE 'A%' $$` | an `ExpressionColumn` equal to `true` |

### Joins

From what the engine can do:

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
- A mapped term takes its columns from one table
  ([rejected](../examples/rejected/term-across-join.map)), and so does a triple term: it is one
  position of the quad ([rejected](../examples/rejected/triple-term-across-join.map)).
- Each conjunct of `WHERE` names the columns of one table: the conditions of a
  join are given per table. `p.a = 1 OR d.b = 1` could be written as two quad
  mappings with disjoint conditions (`p.a = 1`, and `d.b = 1` with
  `p.a != 1 OR p.a IS NULL`); v1 does not split it
  ([rejected](../examples/rejected/join-or-across-tables.map)).

### Columns in a condition

Two columns compared in `WHERE` have the same SQL type, as in a join; otherwise a load error
([rejected](../examples/rejected/condition-of-different-types.map)). With `old_id = new_id` over an
`int4` and an `int8`, a query that asks for 1 in both gives the engine `'1'::int4 = '1'::int8`. For
the engine these are two different constants, so it takes the condition for a contradiction, and the
row would silently disappear. The author writes an expression, `$$ old_id = new_id $$`.

A column compared with itself, `boss = boss`, is a load error
([rejected](../examples/rejected/column-equals-itself.map)). SQL leaves out the rows with NULL, but
the engine takes the comparison for always true (`Condition.addAreEqual`) and keeps them. The
author writes `boss IS NOT NULL`.

### Constants in a condition

A constant in `WHERE` has the type of the column it is compared with. For `int2`, `int4`,
`int8`, `bool` and `varchar` the loader writes it in the engine's form
([Q7](q07-constant-arguments.md)); of any other type it gives the engine an expression,
`price = ('1')::numeric`. The engine compares constants by their text, and one `numeric` column may
be an `xsd:decimal` (`1.0`) as well as an `xsd:integer` (`1`), so no form is right for both:
with `WHERE price = 1` a query for `1.0` would give `price = '1' AND price = '1.0'`, which the
engine takes for a contradiction, and the row would silently disappear.

### Expressions in a condition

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
  expression in a term. How it names its columns, and that its value does not change during a
  query, is in [Q7](q07-constant-arguments.md) for both.

Tried on the engine's `next` (`4e6e749f`) with the condition of `Concept.java`: 8 queries gave the
same rows for the expression, for `SOURCE $$ … $$` and for a `VIEW` with its key. A query for the
label and the condition of one row read the table once with the expression, and joined the view
with the table in the other two.

## Why

- The rules for joins are limits of the engine, not of this syntax. What does not fit them is an
  error, so the author sees it and writes `$$ SQL $$` or a `VIEW` with its keys
  ([Q32](q32-views.md)).
- An expression in `WHERE` costs one alternative in the grammar, and one unusual condition no
  longer turns the whole table into SQL.
- Spelling: `<>` lexes as TriG's empty IRI and `'2'::int4` as a prefixed name,
  so the language writes `!=` and `int4 '2'`.

## History

Until 2026-12-30 a part of [Q2](q02-sources.md).

- 2026-10-13 · Supervisor's e-mail: `distinct` is complete for one table, per table for a join.
- 2026-12-12 · I asked: how does `WHERE p.active = 1 OR d.public = 1` split over the tables of a join?
- 2026-12-12 · I decided, after comparing the options in Q2: restricted table/join syntax. Proposed from it: one table per conjunct, no `DISTINCT` with `JOIN`.
- 2026-12-26 · Proposed: an OR across tables is not supported in v1, though the engine could take it as two mappings.
- 2026-12-26 · Proposed after the review of the PR: joins form a tree, equal types of join columns, a triple term from one table.
- 2026-12-26 · Proposed after the second review of the PR: `DISTINCT` names no table or column unless quoted (`SOURCE DISTINCT t JOIN u` parsed as a table `distinct` with the alias `t`).
- 2026-12-26 · Proposed after the fourth review of the PR: how a constant of `WHERE` is given to the engine.
- 2026-12-29 · I asked how the engine handles `LIKE` and how the language does. Proposed after trying it on `next`: an SQL expression in `WHERE`.
- 2026-12-30 · Proposed after the fifth review of the PR: the words of SQL's other joins are no aliases (`LEFT JOIN` was read as an inner join), no comparison of a column with itself. Made an item of its own.
- 2026-12-30 · Proposed after the sixth review of the PR: two columns compared in `WHERE` have the same type. Tried on the engine's `Condition`: over `int4` and `int8` it took a true condition for a contradiction.
