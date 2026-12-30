---
id: Q32
title: Views with keys
status: leaning
group: second
split-from: Q2
topic: sources
depends: Q2, Q10
question: How does the engine learn the keys of a source written in SQL?
summary: "`VIEW v AS $$ … $$` names the SQL and declares its keys, foreign keys and NOT NULL columns; `SOURCE v` uses it."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Only `SOURCE $$ … $$` | nothing to declare | the engine knows no key, so it keeps joins it could drop |
| A view made in the database | nothing in the language | the catalog has no keys of a view either |
| **`VIEW` with declared facts** | the facts a table would have, written once | nobody checks them; a wrong one gives wrong results |

## Proposal

```map
VIEW active_people AS $$ SELECT … FROM hr.people p JOIN hr.logins l … $$
    KEY (id)
    NOT NULL (id, name)
    FOREIGN KEY (dept) REFERENCES hr.depts (code)
    MATERIALIZED

MAPPING TARGET ex:person(id) ex:name xsd:string(name) .
SOURCE active_people
```

A view is declared once and known in all files ([Q10](q10-files-and-imports.md)). What the loader
declares (`VirtualTableDefinition`):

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

## Why

`VIEW` gives SQL the facts a table would have, once, so other views can refer
to it; a column's type comes from the query's metadata, as in Phase 1. The words are SQL's.

## Still open

- A view reading another view needs the dependency declared (`USES (v)`, to
  `VirtualTableDefinition.addDependency`), since nothing parses the SQL.
- Whether `MATERIALIZED` should rather be called `NOT INLINED`, since it is a
  hint PostgreSQL may overrule.
- `addUnjoinableColumns` has no syntax; no input uses it.

## History

Until 2026-12-30 a part of [Q2](q02-sources.md).

- 2026-12-12 · I decided, after comparing the options in Q2: explicit virtual-table metadata. Proposed from it: `VIEW … KEY / NOT NULL / FOREIGN KEY / MATERIALIZED`.
- 2026-12-26 · Proposed after checking `VirtualTableDefinition`: columns nullable unless listed in `NOT NULL`, what `MATERIALIZED` does, `USES` to `addDependency`.
- 2026-12-26 · Proposed after the fourth review of the PR: a name without a schema is a view.
- 2026-12-30 · Made an item of its own after the fifth review of the PR.
