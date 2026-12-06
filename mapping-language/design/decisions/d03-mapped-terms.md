---
id: D3
title: Mapped terms class(columns)
status: decided
topic: terms
summary: A term built from columns is written `class(columns)`, e.g. `ex:person(ssn)`.
---

## Decision

- `ex:person(ssn)`, `xsd:string(fname)`: a class applied to columns.
- The class decides how the values become an RDF term.

## Why

- A template (`ex:person/{ssn}`) cannot express every engine IRI class.
- `{col}^^xsd:date` is ambiguous: the engine has three `xsd:date` classes.

Opaque name or IRI: [Q14](q14-class-names.md).
