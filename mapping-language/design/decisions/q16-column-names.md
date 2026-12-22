---
id: Q16
title: Column names
status: leaning
topic: grammar
depends: Q7
question: How are column names written in arguments?
summary: As in SQL; bare names fold to lower case, `"Quoted"` names are exact.
origin: note, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Names as written, case-sensitive | simple | `Name` and `name` differ unlike in SQL |
| **SQL rules** | the column means what it means in SQL | quoting needed for mixed case |

## Proposal

```map
ex:person(id) foaf:name xsd:string("First Name") ;   # a quoted identifier, exact
              ex:kind   ex:kind(source) .            # a keyword is a valid column name
```

Bare names fold to lower case, as in PostgreSQL; `"Quoted"` names are exact.
Only `a`, `true` and `false` can never name a column.

## Why

Arguments are SQL columns, so they follow SQL; keywords as names keep real
schemas (`source`, `class`) writable.

## History

- 2026-12-05 · Supervisor's note, p. 2: parameters “stick to SQL syntax”.
- 2026-12-06 · Proposed in grammar v0.1: column names fold as in SQL.
