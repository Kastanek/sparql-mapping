---
id: Q14
title: Class names are IRIs
status: leaning
group: now
order: 3
topic: grammar
depends: D3, Q10
question: Is `ex:person` in `ex:person(id)` an opaque name or an IRI resolved by `PREFIX`?
summary: An IRI. Built-ins are named by their datatype, e.g. `rdf:langString@en`.
origin: google-doc, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Opaque name (the Google Doc) | close to the engine's string names | `ex:` looks like a prefix but is not |
| **An IRI, resolved by `PREFIX`** | no confusion; unique across files | `rdf:lang` becomes `rdf:langString` |

## Proposal

```map
PREFIX ex: <http://example.org/class/>
IRI CLASS ex:person(id int4) ex:person/{id}     # the class <http://example.org/class/person>
… ex:person(id) …  rdf:langString@en(bio) …      # built-ins: named by their datatype
```

## Why

Functions and procedures are IRIs anyway ([Q20](q20-functions.md),
[Q21](q21-procedures.md)); one naming rule for all, and two files cannot
mean different classes by one name.

## Still open

This reverses a note of the Google Doc, by which `ex:` and `xsd:` in the name of a class have
nothing to do with the prefixes of IRIs. The supervisor's to approve.

## History

- 2026-12-05 · Google Doc, p. 1–2: class names may contain a colon, as the engine's resource classes do, but `ex:` and `xsd:` “have nothing to do with IRI prefixes (so is it not a bit confusing?)”.
- 2026-12-06 · Proposed: make them IRIs resolved by `PREFIX`.
- 2026-12-30 · Proposed after the fifth review of the PR: marked as a departure from the Google Doc, which waits for the supervisor.
