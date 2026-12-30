---
id: Q10
title: Several files
status: leaning
group: now
order: 2
topic: structure
depends: Q1
question: How is a large mapping split into files?
summary: "`IMPORT <file>`; all files form one document with one class namespace."
origin: google-doc, me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Concatenate files in a given order | nothing to write | the order lives outside the files |
| **`IMPORT <file>`** | each file says what it needs | cycles and duplicates to define |
| Separate configurations merged by `addService` | engine has it, classes and overlaps included | each configuration is built and checked on its own, so every one would have to declare the classes it shares |

## Proposal

```map
# chembl.map
PREFIX ex: <http://example.org/>
IMPORT <classes.map>
MAPPING TARGET ex:person(id) a ex:Person . SOURCE hr.people
```

**Files**

- `IMPORT` is relative to the importing file, whatever its `BASE` is.
- It takes a file or a resource of the classpath, never `http:`
  ([rejected](../examples/rejected/import-over-http.map)). A document runs its SQL and loads its Java
  classes with the rights of the deployment, so it has to be trusted as the Java configurations
  are today.
- A file is read once, so cycles are harmless.
- Merging configurations stays in the deployment ([Q31](q31-settings-in-deployment.md)).

**Prefixes**

- `PREFIX` and `BASE` hold in the whole file, also above the line where they stand, and in no
  other file: statements have no order ([Q1](q01-document-structure.md)).
- One prefix with two IRIs in one file is an error
  ([rejected](../examples/rejected/conflicting-prefix.map)), and so are two different `BASE`s. The same
  line twice is harmless.
- A relative IRI, `<person>`, needs a `BASE` in its file, and a `BASE` itself is absolute; otherwise
  it is a load error ([rejected](../examples/rejected/relative-iri-without-base.map)). The same holds
  for templates and for the IRI of a `PREFIX`. TriG would take the address of the document, which for
  a file is another one on every machine. Only `IMPORT` needs no `BASE`, as it never uses one.
- In TriG a prefix holds from its line on and may be redefined. A file that declares each prefix
  once, at the top, means the same in both.

**Names**

- Classes, functions, procedures, views ([Q32](q32-views.md)) and blank-node labels
  ([Q8](q08-blank-nodes.md)) are shared by all files.
- A name declared twice is an error, for every kind of declaration and also when both say the
  same. IRIs are compared after prefix expansion.

| Names of one kind | Declared twice, the engine |
| --- | --- |
| `IRI CLASS`, `LITERAL CLASS`, `DATATYPE` together, as a term uses them alike ([rejected](../examples/rejected/duplicate-class.map)) | refuses two different IRI classes and two different datatypes, and does not see the other pairs |
| `FUNCTION`; `PROCEDURE` ([rejected](../examples/rejected/duplicate-function.map)) | keeps the last one and says nothing |
| `VIEW` | refuses two different ones |
| the id of a `MAPPING` | does not see it |

- A built-in name cannot be declared ([rejected](../examples/rejected/redeclared-builtin.map)): the
  datatypes the engine has a class for, `rdf:langString`, `rdf:PlainLiteral`, `rdfs:Resource`
  ([Q27](q27-special-class-names.md)). A `FUNCTION xsd:int(…)` would never be called, as the engine
  reads the call as a cast.

## Why

The production mapping is far too large for one file, and its files share class
definitions, so together they form one document, in which a class is declared once.

## History

- 2026-12-05 · Google Doc, p. 4: splitting into files “will be a necessity” and class definitions must be shared; an import section, an import directive or concatenation.
- 2026-12-05 · Proposed: one logical document with an import directive.
- 2026-12-12 · I asked about import cycles, one class declared under two prefixes, and `addService` of two configurations.
- 2026-12-12 · Proposed: a cycle is harmless (each file is read once), a duplicate class is an error, `addService` stays in the deployment (D6, now Q31).
- 2026-12-26 · Proposed after the fourth review of the PR: the reason against `addService` corrected (it takes the classes and overlaps over), names of views shared by all files.
- 2026-12-30 · Proposed after the fifth review of the PR: where `PREFIX` and `BASE` hold, conflicting prefixes, names declared twice for every kind of declaration, built-in names, no import over `http:`. The item said “prefixes stay per file, as in TriG”, which left open whether their order matters.
- 2026-12-30 · Proposed: a relative IRI needs a `BASE`; the item did not say what it means without one.
