---
id: Q7
title: Constants as arguments
status: leaning
topic: terms
depends: D3
question: May a mapped term take a constant, e.g. `xsd:date(d, '0'::int4)`?
summary: No, a constant belongs in the source SELECT.
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Allow constants | `xsd:date(d, '0'::int4)` in place | arguments would need SQL's literal syntax; a constant is a column the source could give |
| **Columns only** | arguments are names, nothing else | a constant goes to the source or a selector |

## Proposal

Arguments are column names only.

```map
ex:person(id) ex:born xsd:date@Z(born) .                        # a fixed zone: a selector
ex:person(id) ex:born xsd:date(born, zone) .                    # a zone per row: a column
SOURCE $$ SELECT id, born, 0 AS zone FROM hr.people $$           # a constant: in the SELECT
```

## Why

Supervisor's note leans the same way; arguments then follow SQL's name rules
([Q16](q16-column-names.md)) and nothing else.
