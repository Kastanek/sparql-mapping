---
id: Q17
title: Explicit reifiers
status: leaning
topic: grammar
depends: D2, Q8
question: Must every reifier be written explicitly?
summary: "Yes: `<< s p o ~ r >>`, `~ r {| … |}`; no bare `~`."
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

A bare `~` and `{| … |}` without a reifier are rejected
([invalid](../examples/invalid/implicit-reifier.map)).

## Why

The same reason as for `[ … ]` (D2).
