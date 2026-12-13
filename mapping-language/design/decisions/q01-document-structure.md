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

| Option | Looks like | For | Against |
| --- | --- | --- | --- |
| Sections (Ontop) | `[PrefixDeclaration]`, `[MappingDeclaration]` | familiar from Ontop | needs an import section; a class sits far from its use |
| **Statements (TriG, Virtuoso)** | `PREFIX …`, `IRI CLASS …`, `MAPPING …` | continues TriG's `PREFIX`; imports are one more statement | grouping is a convention |

## Proposal

A document is a sequence of statements in any order; each starts with a
keyword, so none needs a terminator.

```map
PREFIX ex: <http://example.org/>
IMPORT <classes.map>

MAPPING TARGET ex:person(id) a ex:Person . SOURCE hr.people
```

## Why

The keyword says what a statement is without any context. Keeping classes
together (D5) stays a convention: a classes file the mapping files import.
