---
id: Q5
title: Enum, list, generic, custom classes
status: leaning
topic: iri
depends: D3, Q1
question: How are the IRI classes that are not templates written?
summary: Declarative `ENUM`, `IN`, `FUNCTION … MATCHING`; `JAVA` only for custom classes.
---

## Proposal

| Written | Engine |
| --- | --- |
| `ENUM { 'dev' -> ex:Developer, … }` | `EnumUserIriClass` |
| `IN onto.terms(iri)` | `ListUserIriClass` |
| `FUNCTION chem.compound_iri MATCHING "…"` | `GenericUserIriClass` |
| `JAVA "com.example.MyClass"` | any `UserIriClass` |

## Still open

- Constructor arguments of a `JAVA` class.
- `SqlCheck` of a generic class.
