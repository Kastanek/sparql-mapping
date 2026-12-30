---
id: Q6
title: Language tags and time zones
status: leaning
topic: literals
depends: D4
question: How does a literal class get its language tag or time zone?
summary: An `@selector` for fixed values; one more column for per-row values; no selector, no zone.
origin: google-doc, proposal
---

## Options

| Option | Looks like | For | Against |
| --- | --- | --- | --- |
| A constant argument | `xsd:date(d, '0'::int4)` | no new syntax | mixes columns and constants ([Q7](q07-constant-arguments.md)) |
| Generics | `xsd:date<Z>(d)` | general | `<…>` is an IRI in TriG |
| **A selector** | `xsd:date@Z(d)`, `rdf:langString@en(v)` | reads like TriG's `"x"@en` | only for tags and zones |

## Proposal

| Written | Engine class |
| --- | --- |
| `rdf:langString@en(v)` | `LangStringWithTagClass.get("en")` |
| `rdf:dirLangString@en--ltr(v)` | `DirLangStringWithTagClass` |
| `rdf:langString(v, tag)` | `LangStringClass`, the tag in lower case (below) |
| `rdf:dirLangString@ltr(v, tag)`, `rdf:dirLangString@rtl(v, tag)` | `rdfLtrLangString`, `rdfRtlLangString` (`DirLangStringClass`) |
| `xsd:date(d)` | no zone ([Q27](q27-special-class-names.md)) |
| `xsd:date@Z(d)`, `xsd:date@+01:00(d)` | `DateInZoneClass` |
| `xsd:date(d, zone)` | `date@2c` |
| `xsd:date@zoned(d)` | `date@1c` ([Q27](q27-special-class-names.md)) |

`xsd:dateTime` has the same forms but the plain one: `xsd:dateTime(t)`, without a zone, is a load
error, as the engine has no column for it ([Q27](q27-special-class-names.md),
[rejected](../examples/rejected/datetime-without-zone.map)).

The engine has a class per direction and none that reads it from a column, so
`rdf:dirLangString` always names it
([rejected](../examples/rejected/direction-missing.map)). Rows of both directions
take two mappings, each with its `WHERE`. After `rdf:langString` a selector is
always a language tag, `@ltr` too, and a direction there, `rdf:langString@en--ltr(v)`, is a load
error ([rejected](../examples/rejected/direction-on-langstring.map)): RDF 1.2 has a datatype of
its own for it.

```map
ex:person(id) schema:description rdf:langString@en(bio) ;
              schema:birthDate   xsd:date@Z(born) ;
              ex:since           xsd:date(start, zone) ;
              ex:until           xsd:date(stop, $$ coalesce(stop_zone, -2147483648) $$) .  # NULL: no zone
```

A tag or a zone read from a column:

- **Tag.** The engine keeps the tags of a query in lower case and compares them with the column
  as it is, so a row with `en-US` would not be found even by `"Prague"@en-US`. The loader reads
  the column as `(lower((tag)::varchar COLLATE "C"))::varchar`, in `rdf:dirLangString` too. The
  result of a procedure takes no expression, so there the SQL function has to return the tag in
  lower case.
- **Zone.** It is an offset in seconds. A value without a zone holds -2147483648, the engine's
  number for it.
- **NULL.** Both columns are required: a NULL zone or tag gives no triple, as any incomplete term
  ([Q13](q13-partial-null.md)), and does not mean "no zone". A column where it does is written
  with `coalesce`, as above (over a join, in the SQL of the source). A string without a tag is no
  `rdf:langString`: it is mapped as `xsd:string` in a mapping of its own, each with its `WHERE`.

## Why

Google Doc, point 5: not general for now, only language tags, dates and
date-times; the text between `@` and `(` is what a selector class reads.

NULL is not read as "no zone", although it would be shorter: it would have another meaning here
than in every other term. Production stores the number as well (the MeSH loader, a NOT NULL column).

## History

- 2026-12-05 · Google Doc, p. 2–3: not general, only language tags, `xsd:date` and `xsd:dateTime`: `rdf:lang@en(value)`, `xsd:date@+01:00(date)`, generally `rdf:lang(value, tag)`, `xsd:date(date, zone)`; a selector class reads the text between `@` and `(`. The proposal follows it.
- 2026-12-12 · Proposed: aligned with Q27: no selector, no zone.
- 2026-12-26 · Proposed after the second review of the PR: `rdf:dirLangString@ltr(v, tag)` for a direction with a tag per row.
- 2026-12-26 · Proposed after the fourth review of the PR: tags from a column in lower case, the number for "no zone", what NULL means. The design did not say any of it.
- 2026-12-30 · Proposed after the fifth review of the PR: a direction is written with `rdf:dirLangString`, and `xsd:dateTime(t)` without a zone does not exist; the item said both differently than Q27 and the examples.
