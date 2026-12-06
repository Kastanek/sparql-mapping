---
id: Q6
title: Language tags and time zones
status: leaning
topic: literals
depends: D4
question: How does a literal class get its language tag or time zone?
summary: An `@selector` for fixed values; one more column for per-row values.
---

## Proposal

| Written | Engine class |
| --- | --- |
| `rdf:langString@en(v)` | `LangStringWithTagClass.get("en")` |
| `rdf:langString@en--ltr(v)` | `DirLangStringWithTagClass` |
| `rdf:langString(v, tag)` | `LangStringClass` |
| `xsd:date@Z(d)`, `xsd:date@+01:00(d)` | `DateInZoneClass` |
| `xsd:date(d)` over `zoneddate` | `date@1c` |
| `xsd:date(d, zone)` | `date@2c` |

The same for `xsd:dateTime`.

## Still open

- Names for the base classes (`genDate`, …) of non-canonical values.
- `xsd:date(d)` over a plain `date` column: no zone, or an error?
