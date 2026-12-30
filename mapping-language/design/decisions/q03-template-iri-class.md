---
id: Q3
title: IRIs from several columns
status: leaning
topic: iri
depends: D3
question: What engine class backs a template with several placeholders, `…/{a}/{b}`?
summary: A new `TemplateUserIriClass` in this module; the loader accepts only templates it can parse back unambiguously.
origin: google-doc, me, proposal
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
IRI CLASS ex:loc(site varchar, code varchar) ex:loc/{site}/{code}        # ok: a / in site is escaped, in code not
IRI CLASS ex:bad(p int4, q int4)             ex:code/{p}{q}              # rejected: 1|23 or 12|3?
IRI CLASS ex:bad2(p int4, q int4)            ex:code/{p}0{q}             # rejected: 1|0|101 or 101|0|1?
```

| Rule | Because |
| --- | --- |
| Every parameter stands in the template exactly once ([Q4](q04-placeholder-syntax.md)) | one left out would give two tuples the same IRI |
| Some text separates every two placeholders | otherwise there is no boundary; an exact width is none, since a value that does not fit it is written longer ([Q4](q04-placeholder-syntax.md)) |
| The text after a number does not start with a digit | a digit there could belong to the number: `{p}0{q}` gives `10101` for (1, 101) and (101, 1) |
| The text between a `varchar` and the next placeholder does not start with `%` ([rejected](../examples/rejected/percent-after-string.map)) | it could belong to an escaped value (below): `{p}%25{q}` gives `a%25%25b` for (`a%`, `b`) and (`a`, `%25b`) |
| A number matches its canonical form only (`{n%4+}` rejects `ID00012`), a negative one included | equal IRIs must mean equal tuples |
| A `varchar` followed by another placeholder matches `([^s%]\|%25\|%XX)*`, `s` the first character of the separator and `%XX` its percent-encoded form | the value ends at the first `s` outside an escape; `%` always starts one |
| The last `varchar` matches `.*` | the parts before it have fixed its start, and the text after it is fixed |
| A `PATTERN` is tested on the value after the escape is undone, and never replaces the escape | a value may break its `PATTERN`, and a `PATTERN` may allow `s`; without the escape, `site PATTERN "[a-z]+"` would give `ex:loc/a/b/c` for both (`a/b`, `c`) and (`a`, `b/c`) |
| The text found by a lookup (`{c->t(a,b)}`) is treated as a `varchar` | it may contain `s` as well |

Two properties are wanted of every class:

1. Two tuples never give the same IRI.
2. An IRI the class writes is its member and parses back to the same tuple: what a
   query returns, another query finds.

The first always holds, for the results of procedures and functions too. For it,
a `varchar` that is followed by another placeholder is written, character by
character, with `%` as `%25` and `s` percent-encoded, whether it has a `PATTERN` or
not: with `ex:loc/{site}/{code}`, (`a/b`, `c`) gives `ex:loc/a%2Fb/c` and (`a`, `b/c`) gives `ex:loc/a/b/c`.
A value without `%` and `s` is written unchanged, so a `PATTERN` that excludes both
costs nothing. Parsing back undoes the escape. The other values are written as they are.

The second holds unless the data break a promise the author made in the
declaration:

| Promise | A value that breaks it |
| --- | --- |
| `{n%6}`: every value has at most 6 digits and is not negative | written unpadded, no member ([Q4](q04-placeholder-syntax.md)) |
| `PATTERN`: every value matches | written by the rules above, no member; its IRI is still no other tuple's |
| no character that an IRI cannot hold (a space, `<`) | written as it is; no query can name such an IRI |

## Why

- The class itself keeps the properties. Escaping only the separator is cheap: a
  constant IRI is decoded once, and the columns are compared as they are, so
  their indexes work.
- No condition is added to the quad mappings: it would miss the results of
  procedures, and an expression among the conditions stops the engine from
  dropping a join over a foreign key.
- Partially NULL tuples give no triple ([Q13](q13-partial-null.md)); ordering
  uses the engine's default through the IRI string.

## Still open

What a broken promise does. Proposed: the row stays visible under an IRI that no
query finds, as with the engine's classes. The alternatives are to drop the triple
(a condition, with the costs above) or to fail the query. The supervisor's call.

Place: this module (no engine change) or the engine, next to the other user
classes. The supervisor's call.

## History

- 2026-12-05 · Google Doc, p. 2: `ex:person(column)` stands for the template `ex:person/{column}`.
- 2026-12-05 · Proposed from the engine analysis: no engine class covers a template over several columns; a `TemplateUserIriClass` in this module, if the supervisor agrees.
- 2026-12-12 · I asked: `{a}{b}` gives `123` for both `(1, 23)` and `(12, 3)`; may a value contain `/`?
- 2026-12-12 · I decided, after comparing the options: a `TemplateUserIriClass` with clearly defined reversibility requirements. Proposed from it: a separator or an exact width between placeholders, a default pattern, canonical numbers only.
- 2026-12-26 · Proposed after the review of the PR: a separator between every two placeholders (an exact width is no longer enough), no digit after a number, defaults for the last and the other `varchar` parts, escaping instead of filtering.
- 2026-12-26 · Proposed after the second review of the PR: no `%` after an escaped string (it could collide), escaped values and negative numbers are members and parse back, and the promises on which the rest depends are listed.
- 2026-12-26 · Proposed after the third review of the PR, correcting the previous entries: strings with a `PATTERN` and looked-up texts are escaped too. Trusting the `PATTERN` let two rows share an IRI.
- 2026-12-30 · Proposed after the fifth review of the PR: every parameter exactly once in the template.
