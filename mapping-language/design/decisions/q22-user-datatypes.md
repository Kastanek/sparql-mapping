---
id: Q22
title: User datatypes
status: leaning
group: second
topic: extensions
depends: Q9, Q14, Q25
question: How is a datatype backed by a PostgreSQL type declared, and how are its literals mapped?
summary: "`DATATYPE ex:intarray int4[] JAVA \"…\"`; then `ex:intarray(col)` like a built-in."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Declarative: `PATTERN "…"`, every valid form canonical | no Java | wrong when one value has several forms (`{1,2}` vs `{01, 02}`) |
| **A Java subclass of `UserDatatype`** | what the engine needs | Java |

## Proposal

```map
DATATYPE ex:intarray int4[] JAVA "cz.iocb.sparql.example.IntArrayDatatype"

MAPPING TARGET ex:row(id) ex:values ex:intarray(numbers) . SOURCE example.data
```

The canonical literal class is named by the datatype IRI, as built-ins are
(D4), so `ex:intarray` works in mappings and signatures alike. The loader gives the
engine the catalog's name of the type (`_int4` for `int4[]`), which the columns
carry ([Q30](q30-column-types.md)).

## Why

On `next`, validity and the canonical form of lexical forms are decided in Java
at translation time (constants in queries), so SQL cannot supply them.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9). Proposed: Java is required, since `next` validates lexical forms in Java.
- 2026-12-26 · Proposed after the review of the PR: the catalog's name of an array type.
