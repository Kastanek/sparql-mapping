---
id: Q15
title: Lexing the selector
status: leaning
topic: grammar
depends: Q6
question: How is `@+01:00` lexed next to TriG's `@en`?
summary: A dedicated `ZONE` token; `@en` and `@Z` stay TriG's `LANG_DIR`.
origin: google-doc, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| **A `ZONE` token** | exact; "not general for now" (the Google Doc) | a token per new kind |
| One generic selector token | general | would swallow literal tags (`"x"@en,`) |

## Proposal

`ZONE ::= '@' [+-] [0-9]{2} ':' [0-9]{2}`; `@en`, `@Z`, `@zoned` stay TriG's
`LANG_DIR`.

```map
xsd:dateTime@+01:00(at)    xsd:date@Z(day)    rdf:langString@en(label)
```

## Why

`@+01:00` is no valid language tag, so a token of its own cannot clash with
TriG.

## History

- 2026-12-05 · Google Doc, p. 3: `xsd:date@+01:00(date)`.
- 2026-12-06 · Proposed in grammar v0.1: `@+01:00` is no language tag, so it gets a token of its own.
