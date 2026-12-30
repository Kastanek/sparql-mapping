---
id: Q24
title: Overlapping IRI classes
status: leaning
group: second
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

Without a declaration the engine takes two classes for disjoint. The loader compares every two
classes that are not declared and warns when they may share an IRI, naming both:

| Class | What is compared |
| --- | --- |
| template | its text, where a placeholder stands for a run of characters: digits and `-` for an integer, any for a string or a looked-up text |
| string with a `PATTERN` of one character class (`[^/]*`, `[A-Z]{2,4}`), in a lookup too | a run of the characters of that class; any other `PATTERN` counts as any text |
| string before another placeholder | any text, whatever its `PATTERN`: it is written escaped, so it may hold `%` and digits the `PATTERN` does not allow ([Q3](q03-template-iri-class.md)) |
| `ENUM` | its IRIs, one by one, by the pattern of the other class |
| `IN`, `FUNCTION … MATCHING`, `JAVA` | not checked, except with an `ENUM` where the class has a pattern; the documentation of the loader says so |

```map
IRI CLASS ex:dept(code varchar)                ex:dept/{code}
IRI CLASS ex:unit(site varchar, code varchar)  ex:dept/{site}/{code}   # warning: both may hold ex:dept/a/b
```

It is a warning, not an error: the classes may allow an IRI that no row has, and widths and
longer patterns are not looked at. Between two templates no overlap is missed, unless the data break a `PATTERN`. The author
narrows a `PATTERN` (`code varchar PATTERN "[^/]*"`), declares the `OVERLAP`, or leaves the
warning be.

## Why

A wrong disjointness silently drops results, so the declaration should be a
visible statement, not a side clause. The author does not see a missing one, though:
a last string without `PATTERN` matches anything, so an overlap is easy to write.

How much to compare was tried on the 207 templates of production whose beginning is written in
the code (`repos/server/config`, counted by a script):

| Compared | Warnings |
| --- | --- |
| the text before the first placeholder | 164: ChEMBL alone has a class for every `CHEMBL{id}#alogp`, `CHEMBL{id}#hba`, … |
| the text before the first and after the last placeholder | 25, most of them `CHEMBL{id}` with each of those |
| **as above, with the characters a placeholder may hold** | 2: `molmedb:substance` and `molmedb:obsoleted_substance`, `pubchem:gene` and `pubchem:gene_symbol` |

Production has no template with two placeholders, so counting a string before another one as any
text adds no warning there.

The last one is a short loop over the two templates. An exact answer, the intersection of the
automata of the regular expressions, would need a library, which a warning is not worth.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9). Proposed: a statement of its own.
- 2026-12-26 · Proposed after checking the engine: overlaps applied once all classes are declared.
- 2026-12-26 · Proposed after the third review of the PR: a warning for undeclared overlaps, by automata.
- 2026-12-26 · Proposed after the fourth review of the PR: no automata. Comparing only the beginnings was the first idea; tried on production's templates it gave 164 warnings, so the characters of the placeholders are compared too.
- 2026-12-30 · Proposed after the fifth review of the PR: a string before another placeholder counts as any text. By its `PATTERN` the escaped values were left out, and an overlap could be missed.
