---
id: Q25
title: Java class references
status: leaning
topic: extensions
depends: Q5, Q21, Q22, Q23
question: How does a document refer to a Java class, and how does the class get its arguments?
summary: "`JAVA \"fqcn\"(\"arg\", …)`; a fixed constructor per kind, string arguments appended."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| A class name only | simple | `MyUserIriClass` needs a prefix |
| Named arguments | self-describing | a mini-language for Java |
| **String arguments after a fixed constructor** | covers the inputs | the class parses its strings |

## Proposal

| Kind | Constructor called |
| --- | --- |
| `IRI CLASS n(p t, …) JAVA "C"(a, …)` | `C(String name, List<SqlType> types, String a, …)` |
| `DATATYPE d t JAVA "C"(a, …)` | `C(Iri iri, String name, UserType type, String a, …)` |
| `LITERAL CLASS n SUBSET OF o JAVA "C"(a, …)` | `C(String name, CanonicalLiteralClass original, String a, …)` |
| `SPECIALIZED BY JAVA "C"(a, …)` | `C(String a, …)` |

```map
IRI CLASS cls:userclass(x int2, y int4)
    JAVA "cz.iocb.sparql.example.MyUserIriClass"("http://example.com/my/ID")
```

A class that needs the database before it is built (production's
`OntologyResource` reads its patterns from a table) has the same constructor with a
`SparqlDatabaseConfiguration` in front, from which it takes the connection pool.
The loader looks for that constructor first, then for the one in the table.

## Why

What the language already knows (name, SQL types, datatype IRI) is passed by
the loader; only the rest is written. The class must be on the deployment's
classpath, as configuration classes are today.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9), whose `MyUserIriClass` takes a constructor argument. Proposed as above.
- 2026-12-26 · Proposed after the review of the PR: an optional leading `SparqlDatabaseConfiguration`, for production's `OntologyResource`.
