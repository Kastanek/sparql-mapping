---
id: Q4
title: Template placeholders
status: leaning
topic: iri
depends: Q3
question: What can a template placeholder express?
summary: "`{c}`, `{c%6}` exact, `{c%6+}` minimal width; regex as `PATTERN`; no encoding."
---

## Options

| Question | Options | Chosen |
| --- | --- | --- |
| Zero padding | `{c%5}` (the note) · printf `{c:05d}` · a clause `WIDTH 5` | `{c%5}`, `{c%5+}` |
| Allowed values | regex in the placeholder · `PATTERN` at the parameter | `PATTERN`, beside the SQL type |
| Encoding | percent-encode (R2RML) · insert as is | as is |

## Proposal

| Written | Meaning | Engine |
| --- | --- | --- |
| `{id}` | the value as is | length 0 |
| `{id%6}` | exactly 6 characters, zero-padded | length 6 |
| `{id%6+}` | at least 6, zero-padded | length −6 |
| `(code varchar PATTERN "[A-Z]+")` | allowed values | pattern |
| `{id->geo.countries(id,qid)}` | value looked up in a table | `MapUserIriClass` |

```map
IRI CLASS ex:person(id int4)                         ex:person/{id%6}
IRI CLASS ex:dept(code varchar PATTERN "[A-Z]{2,4}") ex:dept/{code}
```

## Why

- Exact and minimal width map onto the sign of `IntegerUserIriClass.length`;
  the exact one is cheaper to parse back (supervisor's note).
- No encoding: the engine's classes insert values as is, and a decoding inverse
  could not use an index (Phase 1's lesson with R2RML templates). `PATTERN`
  keeps values IRI-safe.
