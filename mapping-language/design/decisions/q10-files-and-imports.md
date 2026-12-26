---
id: Q10
title: Several files
status: leaning
topic: structure
depends: Q1
question: How is a large mapping split into files?
summary: "`IMPORT <file>`; all files form one document with one class namespace."
origin: note, me, proposal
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

- `IMPORT` is relative to the importing file; prefixes stay per file, as in TriG.
- Classes, blank-node labels and names of views ([Q2](q02-sources.md)) are shared by all files.
- A file is read once, so cycles are harmless.
- One class IRI, one declaration, compared after prefix expansion
  ([rejected](../examples/rejected/duplicate-class.map)).
- Merging configurations stays in the deployment ([Q31](q31-settings-in-deployment.md)).

## Why

The production mapping is far too large for one file, and its files share class
definitions, so together they form one document, in which a class is declared once.

## History

- 2026-12-05 · Supervisor's note, p. 4: splitting into files “will be a necessity” and class definitions must be shared; an import section, an import directive or concatenation.
- 2026-12-05 · Proposed: one logical document with an import directive.
- 2026-12-12 · I asked about import cycles, one class declared under two prefixes, and `addService` of two configurations.
- 2026-12-12 · Proposed: a cycle is harmless (each file is read once), a duplicate class is an error, `addService` stays in the deployment (D6, now Q31).
- 2026-12-26 · Proposed after the fourth review of the PR: the reason against `addService` corrected (it takes the classes and overlaps over), names of views shared by all files.
