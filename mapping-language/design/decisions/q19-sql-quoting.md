---
id: Q19
title: Quoting SQL
status: leaning
group: details
topic: sources
depends: Q2
question: How is SQL text delimited in a document?
summary: PostgreSQL dollar quoting `$$ … $$`, raw text without escapes.
origin: proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| `"""…"""` (a TriG string) | no new token | `\` must be doubled in SQL regexes |
| **`$$…$$` (PostgreSQL)** | raw text; known to PostgreSQL users | a new token |

## Proposal

```map
SOURCE $$
    SELECT id, regexp_replace(code, '\s+', '') AS code FROM hr.people
$$
```

The text between `$$` is passed to PostgreSQL unchanged.

An SQL constant outside `$$` (in `WHERE`, as an argument) follows SQL as well:
`'O''Brien'`, and in `'App\Models'` the backslash is itself. Strings of the target,
of `PATTERN` and of `ENUM` are TriG's, with its escapes. A constant with
a backslash right before a quote (`'C:\'`) or a quote at its start or end
(`'''quoted'''`) cannot be written so, since TriG's strings read these otherwise. It goes
into `$$`: as an argument an expression, `$$ 'C:\' $$`, and in a `WHERE` the whole source.

## Why

SQL is copied from `psql` and back; escapes would make that error-prone.

## Still open

`$tag$ … $tag$` for SQL containing `$$`: ANTLR cannot match the two tags without
a target-specific lexer predicate.

## History

- 2026-12-06 · Proposed in grammar v0.1.
- 2026-12-26 · Proposed after the second review of the PR: SQL's rules in constants outside `$$`.
- 2026-12-26 · Proposed after the third review of the PR: a constant with a backslash before a quote, or a quote at its edge, needs `$$`.
