---
id: Q23
title: Subset literal classes
status: leaning
group: second
topic: literals
depends: D4, Q9, Q14, Q25
question: How is a literal class narrowed to the literals a column actually holds?
summary: "`LITERAL CLASS ex:molfile SUBSET OF xsd:string`, optionally `JAVA` for a custom match."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Plain `xsd:string` everywhere | nothing to declare | the engine joins molfiles with labels and finds nothing, slowly |
| **Named subsets** | the engine prunes joins of two different subsets at translation | a declaration, and the other strings need a subset too |

## Proposal

```map
LITERAL CLASS cls:pubchemMolfile SUBSET OF xsd:string
LITERAL CLASS cls:otherString    SUBSET OF xsd:string
LITERAL CLASS cls:code SUBSET OF xsd:string JAVA "com.example.CodeClass"   # own match()

MAPPING TARGET cls:molfile(id) sio:SIO_000300 cls:pubchemMolfile(molfile) . SOURCE molecules.pubchem
MAPPING TARGET pubchem:compound(id) rdfs:label cls:otherString(title) . SOURCE pubchem.compound_titles
```

- Only two subsets are disjoint with each other. A subset is a subclass of
  `xsd:string`, so a join of `cls:pubchemMolfile` with a plain `xsd:string` is not
  pruned: every other string has to be in a subset as well.
- The author promises that the subsets share no value; a shared one is silently
  lost from joins. There is no `OVERLAP` for literal classes.

## Why

Production has 6 such classes, created at 11 places (`*-molfile`, `string-others`), none with
its own `match`, so the declarative form covers them; `JAVA` remains for one
that needs it.

## Still open

Production does not name the second subset at each use: its configuration turns every
`xsd:string`, constants included, into `string-others`. The language could offer the
same, e.g. `LITERAL CLASS cls:otherString DEFAULT FOR xsd:string`; without it,
constant strings stay plain and their joins are not pruned. In `IdsmConfiguration` these are
279 mappings, 270 of them the definitions of its query prefixes.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9). Proposed from production's 11 subset classes.
- 2026-12-26 · Proposed after the review of the PR, correcting the reason: only sibling subsets are pruned, so the example shows two; a default class left open.
- 2026-12-26 · Fourth review of the PR: production's count corrected, 6 classes at 11 places.
- 2026-12-29 · I asked whether the language covers all production mappings. Counted by converting them: the constant strings that lose their subset.
