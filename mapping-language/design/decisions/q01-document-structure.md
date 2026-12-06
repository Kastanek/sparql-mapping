---
id: Q1
title: Sections or statements?
status: leaning
topic: structure
depends: D1, D5
question: Is a document a set of sections (Ontop) or a sequence of statements (TriG)?
summary: Statements `PREFIX`, `IMPORT`, `IRI CLASS`, `MAPPING`, in any order.
---

## Options

| | For | Against |
| --- | --- | --- |
| Sections (Ontop) | familiar from Ontop | needs an import section; class far from its use |
| Statements (TriG, Virtuoso) | continues TriG's `PREFIX`; class may sit next to its use | grouping is only a convention |

## Proposal

- Statements, each starting with a keyword, so no terminator.
- "IRI classes aside" (D5) as a convention: a classes file that mapping files import.
