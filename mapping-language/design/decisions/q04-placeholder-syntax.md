---
id: Q4
title: Template placeholders
status: leaning
topic: iri
depends: Q3
question: What can a template placeholder express?
summary: "`{c}`, `{c%6}` exact, `{c%6+}` minimal width; regex as `PATTERN`; no encoding."
origin: note, proposal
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
| `{id%6}` | exactly 6 digits, zero-padded | length 6 |
| `{id%6+}` | at least 6 digits, zero-padded | length −6 |
| `(code varchar PATTERN "[A-Z]+")` | allowed values | pattern |
| `{id->geo.countries(id,qid)}` | value looked up in a table | `MapUserIriClass` |

```map
IRI CLASS ex:person(id int4)                         ex:person/{id%6}
IRI CLASS ex:dept(code varchar PATTERN "[A-Z]{2,4}") ex:dept/{code}
```

Rules for the width, from what the engine does with it:

| Rule | Because |
| --- | --- |
| `{c%n}` needs every value in 0 … 10ⁿ−1; the loader adds `c >= 0 AND c < 10ⁿ` to every quad mapping using the class | the engine pads with `lpad`, which cuts a longer value to *n* characters: with `%3`, 123 and 1234 both give `…/123`, and the IRI parses back as 123 |
| `{c%n+}` needs *n* below the digits of the type's largest value (`int2` ≤ 4, `int4` ≤ 9, `int8` ≤ 18) | the engine refuses a larger minimal width |
| *n* is 1 or more, written without a sign | the sign of the engine's length encodes exact/minimal; `%-5` or `%0` would only confuse it ([invalid](../examples/invalid/signed-width.map)) |
| A width only on an integer placeholder | for a string the engine's length is a fixed length without padding, and a minimal one is ignored; a string's shape is its `PATTERN` |

## Why

- Exact and minimal width map onto the sign of `IntegerUserIriClass.length`;
  the exact one is cheaper to parse back (supervisor's note).
- The range condition keeps "one IRI is one value": a value that does not fit
  gives no triple instead of the IRI of another row. A negative value needs no
  condition: its `-` makes an IRI that is not a member of the class.
- No encoding: the engine's classes insert values as is, and a decoding inverse
  could not use an index (Phase 1's lesson with R2RML templates). `PATTERN`
  keeps values IRI-safe.

## History

- 2026-12-05 · Supervisor's note, p. 2: `{column%5}` pads to exactly 5, `{column%5+}` to at least 5; the exact width is cheaper to parse back.
- 2026-12-06 · Proposed: `PATTERN` for string parts, no percent-encoding (Phase 1: a decoding inverse cannot use an index).
- 2026-12-26 · Proposed after checking `IntegerUserIriClass`: the range condition for `%n`, the bound for `%n+`, an unsigned width, width on integers only.
