---
id: Q6
title: Language tags and time zones
status: leaning
topic: literals
depends: D4
question: How does a literal class get its language tag or time zone?
summary: An `@selector` for fixed values; one more column for per-row values; no selector, no zone.
origin: note, proposal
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
| `rdf:langString@en--ltr(v)` | `DirLangStringWithTagClass` |
| `rdf:langString(v, tag)` | `LangStringClass` |
| `rdf:dirLangString@ltr(v, tag)`, `rdf:dirLangString@rtl(v, tag)` | `rdfLtrLangString`, `rdfRtlLangString` (`DirLangStringClass`) |
| `xsd:date(d)` | no zone ([Q27](q27-special-class-names.md)) |
| `xsd:date@Z(d)`, `xsd:date@+01:00(d)` | `DateInZoneClass` |
| `xsd:date(d, zone)` | `date@2c` |
| `xsd:date@zoned(d)` | `date@1c` ([Q27](q27-special-class-names.md)) |

The same for `xsd:dateTime`.

The engine has a class per direction and none that reads it from a column, so
`rdf:dirLangString` always names it
([rejected](../examples/rejected/direction-missing.map)). Rows of both directions
take two mappings, each with its `WHERE`. After `rdf:langString` a selector is
always a language tag, `@ltr` too.

```map
ex:person(id) schema:description rdf:langString@en(bio) ;
              schema:birthDate   xsd:date@Z(born) ;
              ex:since           xsd:date(start, zone) .
```

## Why

Supervisor's note, point 5: not general for now, only language tags, dates and
date-times; the text between `@` and `(` is what a selector class reads.

## History

- 2026-12-05 · Supervisor's note, p. 2–3: not general, only language tags, `xsd:date` and `xsd:dateTime`: `rdf:lang@en(value)`, `xsd:date@+01:00(date)`, generally `rdf:lang(value, tag)`, `xsd:date(date, zone)`; a selector class reads the text between `@` and `(`. The proposal follows it.
- 2026-12-12 · Proposed: aligned with Q27: no selector, no zone.
- 2026-12-26 · Proposed after the second review of the PR: `rdf:dirLangString@ltr(v, tag)` for a direction with a tag per row.
