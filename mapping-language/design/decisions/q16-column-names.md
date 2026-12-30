---
id: Q16
title: Column names
status: leaning
group: details
topic: grammar
depends: Q7
question: How are column names written in arguments?
summary: As in SQL; bare names fold to lower case, `"Quoted"` names are exact.
origin: google-doc, proposal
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
Inside the quotes SQL's rules hold: `""` is a quote and a backslash is itself, so
`"5"" disk"` is the column `5" disk`. A backslash right before a quote (`"a\"b"`,
`"a\"`) cannot be written, as TriG's strings read it as an escape, and neither can a name
that starts or ends with a quote character (`"""x"""`): such a column is renamed in a
`$$ SELECT … $$`.
`true` and `false` in any case are constants, `distinct` belongs to `SOURCE` and `null` to
`IS NULL`, so columns of these names are quoted, as in SQL. `WHERE a = NULL` is therefore an
error, not a comparison with a column `null` ([invalid](../examples/invalid/equals-null.map)).
Other words SQL reserves (`where`, `and`) may stay unquoted here, though not inside `$$`.
`a` is an ordinary name wherever a column, a parameter or an alias stands; it means
`rdf:type` only as a verb.

## Why

Arguments are SQL columns, so they follow SQL; keywords as names keep real
schemas (`source`, `class`) writable.

## History

- 2026-12-05 · Google Doc, p. 2: parameters “stick to SQL syntax”.
- 2026-12-06 · Proposed in grammar v0.1: column names fold as in SQL.
- 2026-12-26 · Proposed after the review of the PR: `a` may name columns, parameters and aliases (`FROM t a` is common SQL).
- 2026-12-26 · Proposed after the second review of the PR: SQL's rules inside quoted names (`"a""b"` was read as a name and an alias), `TRUE` and `FALSE` in any case, `distinct` quoted.
- 2026-12-26 · Proposed after the third review of the PR: no backslash right before a quote. The SQL token used to swallow valid TriG strings (`"5\"" , "6"`).
- 2026-12-26 · Proposed after the fourth review of the PR: `null` quoted; `a = NULL` was read as a column.
