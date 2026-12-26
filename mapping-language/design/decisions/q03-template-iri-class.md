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
IRI CLASS ex:code(p int4, q int4)            ex:code/{p%2}{q}            # ok: exact width
IRI CLASS ex:bad(p int4, q int4)             ex:code/{p}{q}              # rejected: 1|23 or 12|3?
```

| Rule | Because |
| --- | --- |
| Placeholders are separated, or the first has an exact width `{p%n}` | otherwise there is no boundary; the width holds because values that do not fit are filtered out ([Q4](q04-placeholder-syntax.md)) |
| A number matches canonical digits only (`{n%4+}` rejects `ID00012`) | equal IRIs must mean equal tuples |
| A `varchar` without `PATTERN` matches `[^s]+`, `s` the next separator | the separator cannot occur in it |
| A `varchar` with `PATTERN` is trusted to exclude the separator | checking a regex is not worth it in v1 |

## Why

- Rows whose value breaks its part (a `/` in a code, a negative number) give an
  IRI that is not a member, as with the engine's own classes, instead of a wrong
  tuple. A number too long for an exact width would not: padding cuts it, so
  the loader filters such rows out ([Q4](q04-placeholder-syntax.md)).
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
