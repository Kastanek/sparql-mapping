---
id: Q3
title: IRIs from several columns
status: leaning
topic: iri
depends: D3
question: What engine class backs a template with several placeholders, `…/{a}/{b}`?
summary: A new `TemplateUserIriClass` in this module; the loader accepts only templates it can parse back unambiguously.
origin: note, me, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| `GenericUserIriClass` with generated SQL functions | an engine class | the loader would write functions into the database |
| An IRI string column (`BuiltinClasses.iri`, as Phase 1 does) | nothing new | no inverse: a constant IRI in a query cannot use an index |
| **A new `TemplateUserIriClass`** | keeps the inverse parse | new code; must stay unambiguous |

## Proposal

`TemplateUserIriClass` in this module; the loader accepts only templates it can
parse back, since the engine compares columns instead of IRIs (one IRI must
mean one tuple).

```map
IRI CLASS ex:project(dept varchar, no int4)  ex:project/{dept}/{no%3}   # ok: separator, digits
IRI CLASS ex:loc(site varchar, code varchar) ex:loc/{site}/{code}        # ok: site holds no /, code may
IRI CLASS ex:bad(p int4, q int4)             ex:code/{p}{q}              # rejected: 1|23 or 12|3?
IRI CLASS ex:bad2(p int4, q int4)            ex:code/{p}0{q}             # rejected: 1|0|101 or 101|0|1?
```

| Rule | Because |
| --- | --- |
| Some text separates every two placeholders | otherwise there is no boundary; an exact width is none, since a value that does not fit it is written longer ([Q4](q04-placeholder-syntax.md)) |
| The text after a number does not start with a digit | a digit there could belong to the number: `{p}0{q}` gives `10101` for (1, 101) and (101, 1) |
| A number matches canonical digits only (`{n%4+}` rejects `ID00012`) | equal IRIs must mean equal tuples |
| A `varchar` without `PATTERN`, followed by another placeholder, matches `[^s%]+`, `s` the first character of the separator | the value ends at the first `s`; `%` marks an escaped value (below) |
| The last `varchar` without `PATTERN` matches `.+` | the parts before it have fixed its start, and the text after it is fixed |
| A `varchar` with `PATTERN` is trusted to exclude `s` | checking a regex is not worth it in v1 |

A row may hold a value that breaks its part. Its IRI must still differ from the
IRI of every other tuple, so the class writes such a value differently, wherever
it is used (mappings, results of procedures and functions):

| Value | Written |
| --- | --- |
| a `varchar` holding `s` or `%`, not in the last placeholder and without `PATTERN` | with `%` as `%25` and `s` percent-encoded |
| a number that does not fit its width | as it is, without padding ([Q4](q04-placeholder-syntax.md)) |

With `ex:loc/{site}/{code}`, (`a/b`, `c`) gives `ex:loc/a%2Fb/c` and
(`a`, `b/c`) gives `ex:loc/a/b/c`.

## Why

- A value that breaks its part (a `/` in a code, a negative number) gives an IRI
  that is not a member, as with the engine's own classes, never the IRI of another
  tuple. Queries that read the row show it; a query for that IRI does not find it.
- No condition is added to the quad mappings: it would miss the results of
  procedures, and an expression among the conditions stops the engine from
  dropping a join over a foreign key.
- Partially NULL tuples give no triple ([Q13](q13-partial-null.md)); ordering
  uses the engine's default through the IRI string.

## Still open

Place: this module (no engine change) or the engine, next to the other user
classes. The supervisor's call.

## History

- 2026-12-05 · Supervisor's note, p. 2: `ex:person(column)` stands for the template `ex:person/{column}`.
- 2026-12-05 · Proposed from the engine analysis: no engine class covers a template over several columns; a `TemplateUserIriClass` in this module, if the supervisor agrees.
- 2026-12-12 · I asked: `{a}{b}` gives `123` for both `(1, 23)` and `(12, 3)`; may a value contain `/`?
- 2026-12-12 · I decided, after comparing the options: a `TemplateUserIriClass` with clearly defined reversibility requirements. Proposed from it: a separator or an exact width between placeholders, a default pattern, canonical numbers only.
- 2026-12-26 · Proposed after the review of the PR: a separator between every two placeholders (an exact width is no longer enough), no digit after a number, defaults for the last and the other `varchar` parts, escaping instead of filtering.
