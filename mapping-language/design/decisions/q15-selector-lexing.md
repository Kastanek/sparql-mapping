---
id: Q15
title: Lexing the selector
status: leaning
topic: grammar
depends: Q6
question: How is `@+01:00` lexed next to TriG's `@en`?
summary: A dedicated `ZONE` token; `@en` and `@Z` stay TriG's `LANG_DIR`.
---

## Options

| | For | Against |
| --- | --- | --- |
| `ZONE` token | exact; fits "not general for now" | a new token per new kind |
| one generic token | general | would swallow literal tags (`"x"@en,`) |

## Proposal

`ZONE ::= '@' [+-] [0-9]{2} ':' [0-9]{2}`.
