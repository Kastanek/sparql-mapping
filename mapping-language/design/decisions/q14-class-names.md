---
id: Q14
title: Class names are IRIs
status: leaning
topic: grammar
depends: D3, Q10
question: Is `ex:person` in `ex:person(id)` an opaque name or an IRI resolved by `PREFIX`?
summary: An IRI. Built-ins are named by their datatype, e.g. `rdf:langString@en`.
---

## Options

| | For | Against |
| --- | --- | --- |
| Opaque name (the note) | close to the engine's string names | `ex:` looks like a prefix but is not |
| IRI | no prefix confusion; unique across files | `rdf:lang` becomes the longer `rdf:langString` |

## Proposal

IRI.
