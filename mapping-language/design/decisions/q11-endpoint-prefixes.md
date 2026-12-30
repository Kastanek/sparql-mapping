---
id: Q11
title: Prefixes for the endpoint
status: leaning
group: second
topic: structure
depends: Q1
question: Do a document's prefixes become the endpoint's predeclared query prefixes?
summary: The prefixes of the root document only; imported files keep theirs to themselves.
origin: proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| All prefixes of all files | nothing to write | two files may bind one prefix differently |
| **The root document's** (the one `context.xml` names) | explicit, no new syntax | a prefix wanted in queries is repeated there |
| A statement, e.g. `QUERY PREFIX` | most explicit | new syntax for little gain |

## Proposal

The root document's `PREFIX`es are the endpoint's predeclared prefixes
(`addPrefix`); those of imported files are not.

```map
# idsm.map, named by context.xml
PREFIX sachem: <http://bioinfo.uochb.cas.cz/rdf/v1.0/sachem#>   # usable in queries
IMPORT <chembl.map>                                                # its prefixes are not
```

## Why

Prefixes are per file (Q10), so only one file can speak for the endpoint; the
production code reads them back (`config.getPrefixes().get("sachem")`).

## History

- 2026-12-05 · Proposed from the engine analysis: production reads the prefixes back (`config.getPrefixes()`).
- 2026-12-12 · Proposed: the root document's prefixes only.
