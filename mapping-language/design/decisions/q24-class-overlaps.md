---
id: Q24
title: Overlapping IRI classes
status: leaning
topic: iri
depends: Q9, D5, Q10
question: How does a document say that two IRI classes may share IRIs?
summary: "A statement `OVERLAP ex:a, ex:b`, anywhere in the document; the loader warns of an overlap nobody declared."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| A clause of `IRI CLASS` | next to the class | one direction in one file |
| **A statement `OVERLAP a, b`** | symmetric; classes may live in different files | a separate line to find |

## Proposal

```map
IRI CLASS cls:anyCompound(iri varchar) IN common.compounds(iri)
OVERLAP cls:anyCompound, pubchem:compound
```

The loader applies the `OVERLAP` statements after all classes are declared,
since the engine refuses an overlap of a class it does not know yet.

Without a declaration the engine takes two classes for disjoint. The loader checks it
and warns, naming both classes and an IRI they share:

| Class | IRIs compared |
| --- | --- |
| template, `FUNCTION … MATCHING` | its regular expression; two of them share an IRI if the intersection of their automata is not empty |
| template with a lookup | the same, with the `PATTERN` of the looked-up text, or `.*` |
| `ENUM` | its IRIs, one by one |
| `IN`, `JAVA`, a `PATTERN` with a construct no automaton has (`\b`, a lookahead) | not checked; the documentation of the loader says so |

```map
IRI CLASS ex:dept(code varchar)                ex:dept/{code}
IRI CLASS ex:unit(site varchar, code varchar)  ex:dept/{site}/{code}   # warning: both hold ex:dept/a/b
```

It is a warning, not an error: the patterns may allow an IRI that no row has. The author
then narrows a `PATTERN` (`code varchar PATTERN "[^/]*"`) or declares the `OVERLAP`.

## Why

A wrong disjointness silently drops results, so the declaration should be a
visible statement, not a side clause. The author does not see a missing one, though:
a last string without `PATTERN` matches anything, so an overlap is easy to write.

## Still open

The automata need a library or code of our own. A cheaper check compares only the text
before the first placeholder, but it also warns for classes that differ later
(`ex:person/{id}` and `ex:person/{id}/photo`).

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9). Proposed: a statement of its own.
- 2026-12-26 · Proposed after checking the engine: overlaps applied once all classes are declared.
- 2026-12-26 · Proposed after the third review of the PR: a warning for undeclared overlaps.
