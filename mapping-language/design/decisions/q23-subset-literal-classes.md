---
id: Q23
title: Subset literal classes
status: leaning
topic: literals
depends: Q9, Q14, D4
question: How is a literal class narrowed to the literals a column actually holds?
summary: "`LITERAL CLASS ex:molfile SUBSET OF xsd:string`, optionally `JAVA` for a custom match."
origin: me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Plain `xsd:string` everywhere | nothing to declare | the engine joins molfiles with labels and finds nothing, slowly |
| **A named subset** | the engine prunes such joins at translation | a declaration |

## Proposal

```map
LITERAL CLASS cls:pubchemMolfile SUBSET OF xsd:string
LITERAL CLASS cls:code SUBSET OF xsd:string JAVA "com.example.CodeClass"   # own match()

MAPPING TARGET cls:molfile(id) sio:SIO_000300 cls:pubchemMolfile(molfile) . SOURCE molecules.pubchem
```

## Why

Production declares 11 such classes (`*-molfile`, `string-others`), none with
its own `match`, so the declarative form covers them; `JAVA` remains for one
that needs it.

## History

- 2026-12-12 · I set the goal to cover everything in `r2r-mapping-example` (Q9). Proposed from production's 11 subset classes.
