---
id: D1
title: Target + source, as in Ontop
status: decided
topic: structure
summary: A mapping is a TriG-like target plus an SQL source; the id is optional.
origin: meeting, note
---

## Options

| Option | Looks like | For | Against |
| --- | --- | --- | --- |
| **Target + source (Ontop)** | `TARGET … SOURCE …` | RDF reads as RDF, rows come from SQL | two notations in one file |
| Triples maps in RDF (R2RML) | `rr:subjectMap [ rr:template … ]` | a W3C standard; Phase 1 loads it | verbose; cannot name the engine's classes |
| A statement per quad map (Virtuoso) | `create quad storage …` | close to the engine API | reads as a program, not as data |

## Decision

A mapping is a target (triples) plus a source (rows); the id is optional.

```map
MAPPING ex:people
TARGET  ex:person(id) foaf:name xsd:string(name) .
SOURCE  hr.people
```

## Why

- Supervisor's note, point 1; meeting notes: "similar to Ontop, stick to it".
- The id is optional: inventing ids is tedious and nothing refers to them yet.

## History

- before 2026-12-05 · Meeting: “custom language similar to Ontop, stick to it”.
- 2026-12-05 · Supervisor's note, p. 1: Ontop's `mappingId` / `target` / `source`; the id “at least optional, inventing such ids is a pain”. Recorded as decided.
