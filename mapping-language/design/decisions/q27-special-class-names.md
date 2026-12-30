---
id: Q27
title: Names of the special classes
status: leaning
group: second
topic: literals
depends: Q14, Q6
question: What are the names of classes that have no datatype IRI of their own?
summary: "Existing IRIs: `rdf:PlainLiteral`, `rdfs:Resource`, and `rdfs:Resource@iri` for a column of whole IRIs."
origin: me, proposal
---

## Options

| Class | Options | Chosen |
| --- | --- | --- |
| String of a plain or tagged literal | **`rdf:PlainLiteral`** (OWL 2's datatype for exactly these) · a keyword | an existing IRI |
| Any term, whole | **`rdfs:Resource`** · a keyword | an existing IRI |
| Any IRI, its full text in a column | **`rdfs:Resource@iri(c)`** · `<{c}>` · `IN t(c)` · `xsd:anyURI` | selector; `<{c}>` would be a user class overlapping all others, `IN` needs a table of the IRIs, `xsd:anyURI` is a literal |

## Proposal

```map
ex:person(id) ex:homepage rdfs:Resource@iri(homepage) .   # a varchar holding full IRIs

FUNCTION fulltext:match(rdf:PlainLiteral, xsd:string) RETURNS xsd:boolean AS common.fulltext_match
```

- Each of them takes one column.
- `rdfs:Resource@iri` is the engine's `BuiltinClasses.iri` over one `varchar`, as Phase 1
  uses it. It fits columns with IRIs of many shapes. An IRI class is better where there is
  one: a join of the two converts the terms and cannot use the class's columns.
- `rdf:langString@iri` is still the language tag `iri` ([Q6](q06-parametrised-literals.md)).

The forms of dates and strings with a language are in [Q6](q06-parametrised-literals.md).

## Why

Existing IRIs where there are any; a selector only where one name has several classes.

## History

- 2026-12-12 · Proposed as an open question: `r2r-mapping-example` maps a date without a zone, which clashed with Q6's reading of `xsd:date(d)`.
- 2026-12-12 · I added: keep a missing zone distinct from `@Z`, a fixed offset and a per-row zone; the same for `xsd:dateTime`.
- 2026-12-12 · I decided, after comparing the options: `xsd:date(d)` for plain dates, `@zoned`, `@lexical`. Proposed from it: bare datatypes in signatures, `rdf:PlainLiteral`, `rdfs:Resource`.
- 2026-12-26 · Proposed after checking the engine's date classes: no `xsd:dateTime(t)` in v1, `@lexical` through the universal box; `timestamp` columns left to the supervisor.
- 2026-12-26 · Proposed after the second review of the PR, correcting the previous entries: `@zoned` is not for `timestamptz`.
- 2026-12-26 · Proposed after the third review of the PR: `rdfs:Resource@iri` for a column of full IRIs, which had no class.
- 2026-12-30 · Narrowed after the fifth review of the PR: the forms of dates, `@zoned`, `@lexical` and the question of `timestamp` moved to Q6.
