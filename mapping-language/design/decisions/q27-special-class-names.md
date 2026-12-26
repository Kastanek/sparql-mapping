---
id: Q27
title: Names of the special classes
status: leaning
topic: literals
depends: Q14, Q6, Q20
question: What are the names of classes that have no datatype IRI of their own?
summary: "`xsd:date(d)` has no zone, `@zoned` one column with a zone, `@lexical` the base class; `rdf:PlainLiteral`, `rdfs:Resource`, `rdfs:Resource@iri`."
origin: me, proposal
---

## Options

| Class | Options | Chosen |
| --- | --- | --- |
| Date without zone | **`xsd:date(d)`** · `xsd:date@none(d)` | plain form: the common `date` column |
| Date and zone in one column | `xsd:date(d)` over `zoneddate` (by type) · **`xsd:date@zoned(d)`** | explicit, not by column type |
| Valid literals, lexical form kept | **`xsd:date@lexical(s)`** · a separate class name | selector |
| String of a plain or tagged literal | **`rdf:PlainLiteral`** (OWL 2's datatype for exactly these) · a keyword | an existing IRI |
| Any term, whole | **`rdfs:Resource`** · a keyword | an existing IRI |
| Any IRI, its full text in a column | **`rdfs:Resource@iri(c)`** · `<{c}>` · `IN t(c)` · `xsd:anyURI` | selector; `<{c}>` would be a user class overlapping all others, `IN` needs a table of the IRIs, `xsd:anyURI` is a literal |

## Proposal

```map
ex:person(id) ex:born     xsd:date(born) ;              # date, no zone
              ex:bornText xsd:date@lexical(born_text) ; # any valid form, kept
              ex:joined   xsd:dateTime@Z(joined) ;      # timestamptz: name the zone
              ex:homepage rdfs:Resource@iri(homepage) . # a varchar holding full IRIs

FUNCTION fulltext:match(rdf:PlainLiteral, xsd:string) RETURNS xsd:boolean AS common.fulltext_match
```

- A missing zone is a class of its own, distinct from `@Z`, a fixed offset and
  a zone per row.
- `@zoned` takes the types of `pgsparql` that hold a zone, `sparql.zoneddate` and
  `sparql.zoneddatetime`; over any other type it is a load error.
- `timestamptz` stores an instant and no zone, so an `xsd:dateTime` over it names
  one: `@Z`, `@+01:00`, or a column with the zone, `xsd:dateTime(t, zone)`. `xsd:dateTime(t)` without a zone has no
  column in v1 ([rejected](../examples/rejected/datetime-without-zone.map)): the engine's class for it takes `timestamptz` only, and it has
  no `timestamp` (without zone) type at all.
- `@lexical` is built as Phase 1 builds a lexical datatype override: in the
  engine's universal box from the string column, an ill-typed string being a
  data error. The engine's base class (`genDate`) is not used directly: it
  takes three columns (date, zone, lexical form), not one string.
- `rdfs:Resource@iri` is the engine's `BuiltinClasses.iri` over one `varchar`, as Phase 1
  uses it. It fits columns with IRIs of many shapes. An IRI class is better where there is
  one: a join of the two converts the terms and cannot use the class's columns.
- `rdf:langString@word` is always a language tag (`lexical` is a valid tag).
- In a signature a bare datatype is its one-column class: `xsd:date` there is
  `xsd:date@zoned`.

## Why

- The meaning never depends on the column's SQL type, which a reader of the
  mapping does not see.
- Existing IRIs where there are any; selectors only where a datatype has
  several classes.

## Still open

- Keyword selectors (`@zoned`, `@lexical`, `@iri`) share the slot with language tags;
  the supervisor may prefer another spelling.
- `timestamp` columns (date and time without a zone): should the engine get a
  class for them, so that `xsd:dateTime(t)` maps them, or is a `timestamptz`
  with a named zone enough? The supervisor's call.
- Whether the universal box keeps a non-canonical lexical form as written, as
  `@lexical` promises.

## History

- 2026-12-12 · Proposed as an open question: `r2r-mapping-example` maps a date without a zone, which clashed with Q6's reading of `xsd:date(d)`.
- 2026-12-12 · I added: keep a missing zone distinct from `@Z`, a fixed offset and a per-row zone; the same for `xsd:dateTime`.
- 2026-12-12 · I decided, after comparing the options: `xsd:date(d)` for plain dates, `@zoned`, `@lexical`. Proposed from it: bare datatypes in signatures, `rdf:PlainLiteral`, `rdfs:Resource`.
- 2026-12-26 · Proposed after checking the engine's date classes: no `xsd:dateTime(t)` in v1, `@lexical` through the universal box; `timestamp` columns left to the supervisor.
- 2026-12-26 · Proposed after the second review of the PR, correcting the previous entries: `@zoned` is not for `timestamptz`.
- 2026-12-26 · Proposed after the third review of the PR: `rdfs:Resource@iri` for a column of full IRIs, which had no class.
