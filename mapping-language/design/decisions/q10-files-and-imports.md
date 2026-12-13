---
id: Q10
title: Several files
status: leaning
topic: structure
depends: Q1
question: How is a large mapping split into files?
summary: "`IMPORT <file>`; all files form one document with one class namespace."
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Concatenate files in a given order | nothing to write | the order lives outside the files |
| **`IMPORT <file>`** | each file says what it needs | cycles and duplicates to define |
| Separate configurations merged by `addService` | engine has it | classes of one are unknown to the other, so disjointness breaks |

## Proposal

```map
# chembl.map
PREFIX ex: <http://example.org/>
IMPORT <classes.map>
MAPPING TARGET ex:person(id) a ex:Person . SOURCE hr.people
```

- `IMPORT` is relative to the importing file; prefixes stay per file, as in TriG.
- Classes and blank-node labels are shared by all files.
- A file is read once, so cycles are harmless.
- One class IRI, one declaration, compared after prefix expansion
  ([rejected](../examples/rejected/duplicate-class.map)).
- Merging configurations stays in the deployment (D6).

## Why

Class disjointness is global, so all files must form one document; the
production mapping is far too large for one file.
