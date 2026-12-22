---
id: Q19
title: Quoting SQL
status: leaning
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

## Why

SQL is copied from `psql` and back; escapes would make that error-prone.

## Still open

`$tag$ … $tag$` for SQL containing `$$`: ANTLR cannot match the two tags without
a target-specific lexer predicate.

## History

- 2026-12-06 · Proposed in grammar v0.1.
