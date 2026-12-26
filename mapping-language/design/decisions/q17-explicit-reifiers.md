---
id: Q17
title: Explicit reifiers
status: leaning
topic: grammar
depends: D2, Q8
question: Must every reifier be written explicitly?
summary: "Yes: `<< s p o ~ r >>`, `~ r {| … |}`; no bare `~`."
origin: note, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| TriG's implicit reifier `<< s p o >>` | shorter | a fresh blank node per occurrence: nothing to map it to |
| **Explicit reifier only** | every node comes from a row | more to write |

## Proposal

```map
<< ex:person(person) ex:worksOn ex:project(dept, no) ~ _:assignment(id) >>
    ex:since xsd:date(start, zone) .
```

`<< s p o >>`, a bare `~` and `{| … |}` without a reifier are rejected
([invalid](../examples/invalid/implicit-reifier.map), [bare `~`](../examples/invalid/bare-reifier.map),
[annotation](../examples/invalid/annotation-without-reifier.map)).

## Why

The same reason as for `[ … ]` (D2).

## History

- 2026-12-05 · Supervisor's note, p. 1: no syntax that creates terms implicitly.
- 2026-12-06 · Proposed: TriG 1.2's implicit reifiers fall under the same rule ([`trig-derivation.md`](../trig-derivation.md)).
