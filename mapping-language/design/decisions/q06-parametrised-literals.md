---
id: Q6
title: Languages, dates and time zones
status: leaning
group: now
order: 8
merged: Q15
topic: literals
depends: D4
question: How are strings with a language and dates with a time zone written?
summary: "`@selector` for a fixed tag or zone, one more column for one per row. `xsd:date(d)` has no zone, `@zoned` reads it from the value, `@lexical` keeps the text."
origin: google-doc, me, proposal
---

## Options

| Option | Looks like | For | Against |
| --- | --- | --- | --- |
| A constant argument | `xsd:date(d, '0'::int4)` | no new syntax | mixes columns and constants ([Q7](q07-constant-arguments.md)) |
| Generics | `xsd:date<Z>(d)` | general | `<…>` is an IRI in TriG |
| **A selector** | `xsd:date@Z(d)`, `rdf:langString@en(v)` | reads like TriG's `"x"@en` | only for tags and zones |

| Question | Options | Chosen |
| --- | --- | --- |
| Date without a zone | **`xsd:date(d)`** · `xsd:date@none(d)` | plain form: the common `date` column |
| Date and zone in one column | `xsd:date(d)` over `zoneddate` (by type) · **`xsd:date@zoned(d)`** | explicit, not by column type |
| Valid literal, its text kept | **`xsd:date@lexical(s)`** · a separate class name | selector |
| `@+01:00` in the lexer | **a token `ZONE`** · one token for every selector | exact; one for all would swallow the tags of literals (`"x"@en,`) |

## Proposal

```map
ex:person(id) schema:description rdf:langString@en(bio) ;
              schema:birthDate   xsd:date(born) ;           # no zone
              ex:bornText        xsd:date@lexical(born_text) ; # any valid form, kept
              ex:joined          xsd:dateTime@Z(joined) ;   # timestamptz: name the zone
              ex:since           xsd:date(start, zone) ;    # the zone from a column
              ex:until           xsd:date(stop, $$ coalesce(stop_zone, -2147483648) $$) .  # NULL: no zone
```

### Strings with a language

| Written | Engine class |
| --- | --- |
| `rdf:langString@en(v)` | `LangStringWithTagClass.get("en")` |
| `rdf:dirLangString@en--ltr(v)` | `DirLangStringWithTagClass` |
| `rdf:langString(v, tag)` | `LangStringClass`, the tag in lower case (below) |
| `rdf:dirLangString@ltr(v, tag)`, `rdf:dirLangString@rtl(v, tag)` | `rdfLtrLangString`, `rdfRtlLangString` (`DirLangStringClass`) |

The engine has a class per direction and none that reads it from a column, so
`rdf:dirLangString` always names it
([rejected](../examples/rejected/direction-missing.map)). Rows of both directions
take two mappings, each with its `WHERE`. After `rdf:langString` a selector is
always a language tag, `@ltr`, `@lexical` and `@zoned` too, and a direction there,
`rdf:langString@en--ltr(v)`, is a load error
([rejected](../examples/rejected/direction-on-langstring.map)): RDF 1.2 has a datatype of
its own for it.

### Dates

| Written | Engine class |
| --- | --- |
| `xsd:date(d)` | no zone (`DateInZoneClass`), a value of its own, distinct from `@Z` |
| `xsd:date@Z(d)`, `xsd:date@+01:00(d)` | `DateInZoneClass` |
| `xsd:date(d, zone)` | `date@2c` |
| `xsd:date@zoned(d)` | `date@1c` |
| `xsd:date@lexical(s)` | the universal box, from the string column |

- A fixed zone is at most 14 hours from UTC, with minutes below 60, as in XSD. `@+14:30` and
  `@+99:99` are a load error ([rejected](../examples/rejected/zone-out-of-range.map)): the engine's
  class takes any number, but no date in a query can have such a zone.
- `xsd:dateTime` has the same forms but the plain one. A `timestamptz` stores an instant and no
  zone, so the mapping names one: `@Z`, `@+01:00`, or a column, `xsd:dateTime(t, zone)`.
  `xsd:dateTime(t)` without a zone is a load error
  ([rejected](../examples/rejected/datetime-without-zone.map)): the engine's class for it takes
  `timestamptz` only, and it has no type `timestamp` (without zone) at all.
- `@zoned` takes the types of `pgsparql` that hold a zone, `sparql.zoneddate` and
  `sparql.zoneddatetime`; over any other type it is a load error.
- `@lexical` holds for the other datatypes the engine has a class for as well. It is built as
  Phase 1 builds a lexical datatype override: in the engine's universal box from the string
  column, an ill-typed string being a data error. The engine's base class (`genDate`) is not used
  directly: it takes three columns (date, zone, lexical form), not one string.
- In a signature ([Q20](q20-functions.md), [Q21](q21-procedures.md)) a bare datatype is its
  one-column class: `xsd:date` there is `xsd:date@zoned`.

### A tag or a zone from a column

- **Tag.** The engine keeps the tags of a query in lower case and compares them with the column
  as it is, so a row with `en-US` would not be found even by `"Prague"@en-US`. The loader reads
  the column as `(lower((tag)::varchar COLLATE "C"))::varchar`, in `rdf:dirLangString` too. The
  result of a procedure takes no expression, so there the SQL function has to return the tag in
  lower case.
- **Zone.** It is an offset in seconds. A value without a zone holds -2147483648, the engine's
  number for it. Any other is a whole number of minutes from -50400 to 50400 (14 hours). The loader
  does not look at the rows, so this is up to the author: 90 seconds give a literal that is not
  valid ([Q34](q34-values-without-a-term.md)), and with more than 18 hours the whole query fails
  when the engine writes the result (`Result.dateToString`).
- **NULL.** Both columns are required: a NULL zone or tag gives no triple, as any incomplete term
  ([Q13](q13-partial-null.md)), and does not mean "no zone". A column where it does is written
  with `coalesce`, as above (over a join, in the SQL of the source). A string without a tag is no
  `rdf:langString`: it is mapped as `xsd:string` in a mapping of its own, each with its `WHERE`.

### In the grammar

`ZONE ::= '@' [+-] [0-9]{2} ':' [0-9]{2}`. `@+01:00` is no valid language tag, so a token of its
own cannot clash with TriG. `@en`, `@Z`, `@zoned` and `@lexical` stay TriG's `LANG_DIR`.

## Why

Google Doc, point 5: not general for now, only language tags, dates and
date-times; the text between `@` and `(` is what a selector class reads.

The meaning never depends on the column's SQL type, which a reader of the mapping does not see.

NULL is not read as "no zone", although it would be shorter: it would have another meaning here
than in every other term. Production stores the number as well (the MeSH loader, a NOT NULL column).

## Still open

- Keyword selectors (`@zoned`, `@lexical`, and `@iri` of [Q27](q27-special-class-names.md)) share
  the slot with language tags; the supervisor may prefer another spelling.
- `timestamp` columns (date and time without a zone): should the engine get a
  class for them, so that `xsd:dateTime(t)` maps them, or is a `timestamptz`
  with a named zone enough? The supervisor's call.
- Does `@lexical` also hold for a datatype the engine has no class for, `xsd:gYear@lexical(year)`?
  The R2RML loader maps such a column: the literal keeps its text and its datatype, and the text
  is not checked (`docs/r2rml-conformance.md`, 10.3). Here nothing says how to write it. If any
  IRI may stand there, a misspelt name of a class is no longer an error.
- Whether the universal box keeps a non-canonical lexical form as written, as
  `@lexical` promises.

## History

- 2026-12-05 · Google Doc, p. 2–3: not general, only language tags, `xsd:date` and `xsd:dateTime`: `rdf:lang@en(value)`, `xsd:date@+01:00(date)`, generally `rdf:lang(value, tag)`, `xsd:date(date, zone)`; a selector class reads the text between `@` and `(`. The proposal follows it.
- 2026-12-05 · (Q15) Google Doc, p. 3: `xsd:date@+01:00(date)`.
- 2026-12-06 · (Q15) Proposed in grammar v0.1: `@+01:00` is no language tag, so it gets a token of its own.
- 2026-12-12 · Proposed: aligned with Q27: no selector, no zone.
- 2026-12-12 · (Q27) Proposed as an open question: `r2r-mapping-example` maps a date without a zone, which clashed with the reading of `xsd:date(d)` here.
- 2026-12-12 · (Q27) I added: keep a missing zone distinct from `@Z`, a fixed offset and a per-row zone; the same for `xsd:dateTime`.
- 2026-12-12 · (Q27) I decided, after comparing the options: `xsd:date(d)` for plain dates, `@zoned`, `@lexical`. Proposed from it: bare datatypes in signatures.
- 2026-12-26 · Proposed after the second review of the PR: `rdf:dirLangString@ltr(v, tag)` for a direction with a tag per row.
- 2026-12-26 · Proposed after the fourth review of the PR: tags from a column in lower case, the number for "no zone", what NULL means. The design did not say any of it.
- 2026-12-26 · (Q27) Proposed after checking the engine's date classes: no `xsd:dateTime(t)` in v1, `@lexical` through the universal box; `timestamp` columns left to the supervisor.
- 2026-12-26 · (Q27) Proposed after the second review of the PR, correcting the previous entries: `@zoned` is not for `timestamptz`.
- 2026-12-30 · Proposed after the fifth review of the PR: a direction is written with `rdf:dirLangString`, and `xsd:dateTime(t)` without a zone does not exist; the item said both differently than Q27 and the examples.
- 2026-12-30 · Put together after the fifth review of the PR: every form of a date is here, `@zoned`, `@lexical` and the question of `timestamp` came from Q27, the token `ZONE` from Q15, which is gone. New is only the question of datatypes without a class in the engine. Their entries are marked above.
- 2026-12-30 · Proposed after the sixth review of the PR: the range of a zone, fixed or from a column. The engine's `DateInZoneClass` took even `+99:99`.
