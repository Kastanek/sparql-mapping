---
id: Q17
title: Explicit reifiers
status: leaning
topic: grammar
depends: D2, Q8
question: Must every reifier be written explicitly?
summary: "Yes: `<< s p o ~ r >>`, `~ r {| … |}`; no bare `~`."
---

## Context

Without one, TriG creates a fresh blank node per occurrence.

## Proposal

The reifier is mandatory. It may be a blank node, e.g. `~ _:assignment(id)`.
