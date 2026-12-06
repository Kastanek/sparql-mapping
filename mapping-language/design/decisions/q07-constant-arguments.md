---
id: Q7
title: Constants as arguments
status: leaning
topic: terms
depends: D3
question: May a mapped term take a constant, e.g. `xsd:date(d, '0'::int4)`?
summary: No, a constant belongs in the source SELECT.
---

## Proposal

- Arguments are column names only. The supervisor leans the same way.
- This lets arguments follow SQL lexical rules ([Q16](q16-column-names.md)).
