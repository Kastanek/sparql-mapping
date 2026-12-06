---
id: Q9
title: Functions, procedures, datatypes
status: open
topic: coverage
depends: Q1
question: Do functions, procedures, user datatypes and class overlaps belong in the language?
summary: —
---

## Context

Not covered by the supervisor's note, but needed to "fully exploit the engine".

| Engine API | Shape |
| --- | --- |
| `FunctionDefinition` | an SQL function with parameters and a result |
| `ProcedureDefinition` | the same, plus an optional Java `ProcedureSpecializer` |
| `UserDatatype`, `UserLiteralClass`, `SubsetLiteralClass` | Java subclasses |
| `addIriClassOverlap(a, b)` | a pair of IRI classes |

## Ideas

- `OVERLAP ex:a ex:b` as a statement.
- `JAVA "…"` references for datatypes and specializers.
