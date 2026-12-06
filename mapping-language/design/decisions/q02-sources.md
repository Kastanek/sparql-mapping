---
id: Q2
title: What a source becomes
status: leaning
topic: sources
depends: D1
question: What does `SOURCE` become in the engine, and how is it written?
summary: A table name or SQL; simple SQL becomes a table, the rest a virtual table.
---

## Context

- The optimiser needs keys, foreign keys and nullability.
- `DatabaseTable` reads them from the catalog; `VirtualTable` has only declared ones.
- Virtual tables are inlined (`NOT MATERIALIZED`) since `f4c94783`.
- `DISTINCT`: complete for one table, per table for joins (supervisor's e-mail).

## Proposal

| Written | Engine |
| --- | --- |
| `SOURCE hr.people` | `DatabaseTable`, facts from the catalog |
| `SOURCE $$ SELECT … FROM t WHERE … $$`, simple | `DatabaseTable` + `Conditions`, or `JoinTableQuadMapping` |
| any other SQL | `VirtualTable` |
| `SOURCE DISTINCT …` | distinct quad mapping |

## Still open

- How to declare the facts of a virtual table.
- How to switch inlining off for an expensive query.
- How much SQL to parse: a parser library, or a few fixed shapes.
