---
id: Q10
title: Several files
status: leaning
topic: structure
depends: Q1
question: How is a large mapping split into files?
summary: "`IMPORT <file>`; all files form one document with one class namespace."
---

## Context

- Class disjointness is global.
- Configurations merged by `addService` would not see each other's classes.

## Proposal

- `IMPORT <classes.map>`, relative to the importing file.
- Prefixes are per file, as in TriG.
- Classes and blank-node labels are shared by all files.
- A file imported twice is read once.
