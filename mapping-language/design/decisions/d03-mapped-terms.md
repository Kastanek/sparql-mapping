---
id: D3
title: Mapped terms class(columns)
status: decided
topic: terms
summary: A term built from columns is written `class(columns)`, e.g. `ex:person(ssn)`.
origin: note
---

## Options

| Option | Looks like | For | Against |
| --- | --- | --- | --- |
| Templates (R2RML, Ontop) | `ex:person/{ssn}`, `{born}^^xsd:date` | readable at the use | covers only prefix + value + suffix IRIs; `^^xsd:date` does not say which date class |
| **A class applied to columns** | `ex:person(ssn)`, `xsd:date@Z(born)` | one form for IRIs, literals and blank nodes; any engine class | the IRI shape is in the class declaration |

## Decision

```map
ex:person(ssn) foaf:name xsd:string(fname) ;
               ex:born   xsd:date@Z(born) .
```

The class decides how the values become an RDF term.

## Why

- The engine has several classes per datatype (`xsd:date`: no zone, fixed zone,
  zone per row) and IRI classes that are no templates (enum, list, generic).
- Supervisor's note, point 3. Templates remain, inside class declarations
  ([Q3](q03-template-iri-class.md), [Q4](q04-placeholder-syntax.md)).

## History

- 2026-12-05 · Supervisor's note, p. 1–2: templates cannot cover every engine class and `{col}^^datatype` is ambiguous; `person({ssn})`, then `ex:person(ssn)` without braces. Recorded as decided.
