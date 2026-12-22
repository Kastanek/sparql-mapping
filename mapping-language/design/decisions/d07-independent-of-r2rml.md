---
id: D7
title: Independent of the R2RML loader
status: decided
topic: scope
summary: A configuration comes from R2RML or from the language, never both.
origin: me
---

## Options

| Option | For | Against |
| --- | --- | --- |
| One configuration from R2RML and the language together | reuse existing R2RML | blank-node segments, class and view names must be coordinated |
| **One or the other** | the loaders stay independent | no mixing |

## Decision

A configuration comes from R2RML or from the language, never both.

## Why

No input needs both, and mixing would need coordination of names and segments.
Decided 2026-12-06.

## History

- 2026-12-06 · I decided: the mapping language is independent and will not be combined with R2RML.
