---
id: Q1
title: Sections or statements?
status: leaning
group: now
order: 1
topic: structure
depends: D1, D5
question: Is a document a set of sections (Ontop) or a sequence of statements (TriG)?
summary: Statements `PREFIX`, `IMPORT`, `IRI CLASS`, `MAPPING`, in any order.
origin: google-doc, proposal
---

## Options

| Option | Looks like | For | Against |
| --- | --- | --- | --- |
| Sections (Ontop) | `[PrefixDeclaration]`, `[MappingDeclaration]` | familiar from Ontop | needs an import section; a class sits far from its use |
| **Statements (TriG, Virtuoso)** | `PREFIX …`, `IRI CLASS …`, `MAPPING …` | continues TriG's `PREFIX`; imports are one more statement | grouping is a convention |

## Proposal

A document is a sequence of statements in any order; each starts with a
keyword, so none needs a terminator. `PREFIX` and `BASE` hold in the whole file, wherever they
stand ([Q10](q10-files-and-imports.md)).

```map
PREFIX ex: <http://example.org/>
IMPORT <classes.map>

MAPPING TARGET ex:person(id) a ex:Person . SOURCE hr.people
```

## Why

The keyword says what a statement is without any context. Keeping classes
together (D5) stays a convention: a classes file the mapping files import.

## History

- 2026-12-05 · Google Doc, p. 3–4: left open: sections, as Ontop's `[PrefixDeclaration]`, or directives (`prefix ex: …`), as Virtuoso's statements.
- 2026-12-05 · Proposed: directives, continuing TriG's `PREFIX`; keeping classes together (D5) as a convention.
- 2026-12-06 · Proposed: the statements and their keywords in grammar v0.1 (Q18).
- 2026-12-30 · Proposed after the fifth review of the PR: “in any order” holds for `PREFIX` and `BASE` too; the rules are in Q10.
