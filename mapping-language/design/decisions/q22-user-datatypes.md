---
id: Q22
title: User datatypes
status: leaning
topic: extensions
depends: Q9, Q14, Q25
question: How is a datatype backed by a PostgreSQL type declared, and how are its literals mapped?
summary: "`DATATYPE ex:intarray int4[] JAVA \"…\"`; then `ex:intarray(col)` like a built-in."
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
(D4), so `ex:intarray` works in mappings and signatures alike.

## Why

On `next`, validity and the canonical form of lexical forms are decided in Java
at translation time (constants in queries), so SQL cannot supply them.
