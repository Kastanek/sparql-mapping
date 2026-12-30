---
id: Q18
title: Statement keywords
status: leaning
group: details
topic: grammar
depends: Q1, Q16
question: Which keywords introduce statements, and how are they written?
summary: "`IRI CLASS`, `MAPPING`/`TARGET`/`SOURCE`, case-insensitive as in TriG."
origin: google-doc, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Reserved lower-case words | simple lexer | columns called `source` or `class` become unwritable |
| **Case-insensitive, reserved only where a statement starts** | as TriG's `PREFIX`; columns keep their names | the grammar lists keywords as names |

## Proposal

| Keyword | Taken from |
| --- | --- |
| `IRI CLASS` | the engine's term; Virtuoso's `create iri class` |
| `MAPPING` / `TARGET` / `SOURCE` | Ontop's `mappingId` / `target` / `source` |
| `FUNCTION`, `PROCEDURE`, `RETURNS`, `VIEW` | SQL |

```map
mapping target ex:a(source) ex:p ex:b(class) . source hr.people
```

## Why

Readers know the words from Ontop, Virtuoso and SQL; case-insensitivity
follows TriG.

## History

- 2026-12-05 · Google Doc, p. 1 and 4: Ontop's `mappingId` / `target` / `source`, the directive `prefix`.
- 2026-12-06 · Proposed: the keywords of grammar v0.1.
