---
id: Q35
title: Keys and hints for real tables
status: open
group: second
topic: sources
depends: Q2, Q30, Q32
question: How does the engine learn what the catalog does not say about a real table?
summary: —
origin: proposal
---

## Context

A `VIEW` declares its facts ([Q32](q32-views.md)), a real table takes them from the catalog. The
engine can be told more:

| Fact | Engine | Production |
| --- | --- | --- |
| a key the catalog does not have | `DatabaseSchema.addPrimaryKeys` | `molfile` of 4 tables, in `IdsmConfiguration` |
| a dictionary table: its rows do not change while the service runs, so they may be read during translation | `addDictionaryTable` | no use found |
| a table worth asking for a row during translation | `addProbedTable` | no use found |
| statistics in place of the catalog's | `addTableStatistics` | no use found |

## Options

| Option | For | Against |
| --- | --- | --- |
| A unique index in the database | nothing in the language; the database keeps the key true | the database has to be changed, not only the mapping |
| A statement about a table, with the hints as clauses of it | next to the mappings that rely on it | nobody checks it, and a wrong key gives wrong results |
| Statistics in the deployment | they change with the data, not with the mapping | one more place |

Neither of the first two is enough for `molfile`: it is `text`, so the loader casts it
([Q30](q30-column-types.md)), and the engine does not match a cast column with a key.

## Still open

- Does the language need keys of real tables, when production has one such column?
- Do the hints belong in the language at all?

There is no syntax yet. One is worth designing only after these two answers.

## History

- 2026-12-26 · Named in [coverage](../coverage.md) as a gap without a proposal: keys of real tables, later the hints too.
- 2026-12-30 · Made an item after the fifth review of the PR, so that it can be commented on.
