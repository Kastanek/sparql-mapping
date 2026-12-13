---
id: Q6
title: Language tags and time zones
status: leaning
topic: literals
depends: D4
question: How does a literal class get its language tag or time zone?
summary: An `@selector` for fixed values; one more column for per-row values; no selector, no zone.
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
| `xsd:date(d)` | no zone ([Q27](q27-special-class-names.md)) |
| `xsd:date@Z(d)`, `xsd:date@+01:00(d)` | `DateInZoneClass` |
| `xsd:date(d, zone)` | `date@2c` |
| `xsd:date@zoned(d)` | `date@1c` ([Q27](q27-special-class-names.md)) |

The same for `xsd:dateTime`.

```map
ex:person(id) schema:description rdf:langString@en(bio) ;
              schema:birthDate   xsd:date@Z(born) ;
              ex:since           xsd:date(start, zone) .
```

## Why

Supervisor's note, point 5: not general for now, only language tags, dates and
date-times; the text between `@` and `(` is what a selector class reads.
