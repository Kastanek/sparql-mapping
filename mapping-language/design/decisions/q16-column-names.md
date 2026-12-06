---
id: Q16
title: Column names
status: leaning
topic: grammar
depends: Q7
question: How are column names written in arguments?
summary: As in SQL; bare names fold to lower case, `"Quoted"` names are exact.
---

## Proposal

- `fname` is a new `NAME` token; it folds to lower case, as in PostgreSQL.
- `"First Name"` is a quoted identifier, not a string.
- Keywords other than `a`, `true`, `false` are accepted as names.
