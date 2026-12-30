---
id: Q9
title: Functions, procedures, datatypes
status: leaning
group: second
topic: extensions
depends: Q1
question: Do functions, procedures, user datatypes and class overlaps belong in the language?
summary: Yes, all of them, each as a statement of its own (Q20–Q25).
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Leave them to a Java subclass of the configuration | no syntax | a deployment configured in two places |
| **A statement each** | one document describes the endpoint | more syntax |

## Proposal

| Engine API | Statement |
| --- | --- |
| `FunctionDefinition` | `FUNCTION f(…) RETURNS c AS schema.fn` ([Q20](q20-functions.md)) |
| `ProcedureDefinition` | `PROCEDURE p(…) RETURNS … AS schema.fn` ([Q21](q21-procedures.md)) |
| `UserDatatype` | `DATATYPE d sqltype JAVA "…"` ([Q22](q22-user-datatypes.md)) |
| `SubsetLiteralClass` | `LITERAL CLASS c SUBSET OF xsd:string` ([Q23](q23-subset-literal-classes.md)) |
| `addIriClassOverlap` | `OVERLAP a, b` ([Q24](q24-class-overlaps.md)) |
| custom Java classes | `JAVA "…"(args)` ([Q25](q25-java-references.md)) |

## Why

The assignment asks to fully exploit the engine; `r2r-mapping-example` and the
production configurations use all of them ([coverage](../coverage.md)).

## History

- 2026-12-05 · Proposed: the Google Doc does not cover functions, procedures, datatypes and overlaps; the assignment asks to fully exploit the engine.
- 2026-12-12 · I set the goal: the language must cover everything in `r2r-mapping-example`, procedures included. Split into Q20–Q26.
