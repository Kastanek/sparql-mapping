---
id: Q13
title: Partially NULL terms
status: leaning
topic: terms
depends: D3, Q3
question: What if only some columns of a multi-column term are NULL?
summary: Only the triples that use the incomplete term are dropped, as in R2RML.
origin: email, me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Let the engine build the IRI anyway | nothing to do | a partial tuple is another IRI than meant |
| Drop the whole row | simple | loses triples whose terms are complete |
| **Drop the triples using the incomplete term** | as R2RML does per term map | an `IS NOT NULL` per column |

## Proposal

```map
TARGET ex:person(id) ex:department ex:dept(site, code) ;
                     ex:name       xsd:string(name) .
```

If only `code` is NULL, the name triple stays and the department triple goes;
if `id` is NULL, both lose their subject. The loader adds `IS NOT NULL` for
every column of a multi-column term to its quad mappings.

## Why

All-NULL columns mean "unbound" to the engine; a partly NULL tuple has no
meaning, and R2RML users expect exactly this.

## History

- 2026-10-13 · Supervisor's e-mail: the engine tolerates NULL in some columns of an IRI, not in all (all NULL encodes unbound).
- 2026-12-05 · Proposed: no triple, as in R2RML.
- 2026-12-12 · I narrowed it: only the triples that use the incomplete term are dropped; the row's other triples stay.
