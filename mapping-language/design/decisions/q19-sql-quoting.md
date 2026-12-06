---
id: Q19
title: Quoting SQL
status: leaning
topic: sources
depends: Q2
question: How is SQL text delimited in a document?
summary: PostgreSQL dollar quoting `$$ … $$`, raw text without escapes.
---

## Options

| | For | Against |
| --- | --- | --- |
| `"""…"""` (TriG string) | no new token | `\` must be doubled in regexes |
| `$$…$$` (PostgreSQL) | raw; known to PostgreSQL users | a new token |

## Proposal

`$$ … $$`, raw text without escapes.

## Still open

- `$tag$ … $tag$` for SQL that itself contains `$$`. ANTLR cannot check that both
  tags match without a target-specific lexer predicate.
