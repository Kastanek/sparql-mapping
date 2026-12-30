---
id: Q4
title: Template placeholders
status: leaning
group: now
order: 6
topic: iri
depends: D3, D5
question: What can a template placeholder express?
summary: "`{c}`, `{c%6}` exact, `{c%6+}` minimal width; regex as `PATTERN`; no encoding."
origin: google-doc, me, proposal
---

## Options

| Question | Options | Chosen |
| --- | --- | --- |
| Zero padding | `{c%5}` (the Google Doc) · printf `{c:05d}` · a clause `WIDTH 5` | `{c%5}`, `{c%5+}` |
| Allowed values | regex in the placeholder · `PATTERN` at the parameter | `PATTERN`, beside the SQL type |
| Encoding | percent-encode (R2RML) · insert as is | as is |

## Proposal

| Written | Meaning | Engine |
| --- | --- | --- |
| `{id}` | the value as is, negative too | length 0, own pattern (below) |
| `{id%6}` | exactly 6 digits, zero-padded | length 6, own rendering (below) |
| `{id%6+}` | at least 6 digits, zero-padded | length −6, own rendering and pattern (below) |
| `(code varchar PATTERN "[A-Z]+")` | allowed values | pattern |
| `{id->geo.countries(id,qid)}` | value looked up in a table; no spaces inside | `MapUserIriClass` |

```map
IRI CLASS ex:person(id int4)                         ex:person/{id%6}
IRI CLASS ex:dept(code varchar PATTERN "[A-Z]{2,4}") ex:dept/{code}
```

Rules for the parameters of a template:

| Rule | Because |
| --- | --- |
| The names of the parameters differ, compared as in SQL ([rejected](../examples/rejected/repeated-parameter.map)) | a placeholder finds its parameter by the name |
| A placeholder names a parameter of the class ([rejected](../examples/rejected/unknown-placeholder.map)) | it is no column of a table |
| Every parameter is in the template ([rejected](../examples/rejected/unused-parameter.map)) | without `{unit}`, (5, `a`) and (5, `b`) give one IRI |
| and only once ([rejected](../examples/rejected/repeated-placeholder.map)) | `…/{a}/{a}` would have to refuse `…/1/2` when it is parsed back; no input needs it |

Rules for a `PATTERN`:

- It belongs to a text: a string column, or what a lookup finds. On an integer parameter without
  a lookup it is a load error ([rejected](../examples/rejected/pattern-on-integer.map)). The loader
  makes the pattern of a number itself, from the width and the type (below), so there would be two;
  the shape of a number is its width.
- It describes the whole value: `[A-Z]` is one letter, not a value with a capital in it.
- It is only the middle of the engine's expression, between the beginning and the end of the IRI. So
  what looks around itself is a load error: `^` and `$` outside `[…]`, `\A`, `\z`, `\Z`, `\G`, `\b`,
  `\B`, a lookahead and a lookbehind ([rejected](../examples/rejected/pattern-with-anchor.map)).
  `^[A-Z]+$` matches `HR` when it stands alone, but never in the IRI `ex:dept/HR`, so no query for
  that IRI would find the row. The author writes `[A-Z]+`, which is the whole value anyway.
- The engine tests an IRI of a query in Java and the IRIs of rows in PostgreSQL (PCRE2), so the
  expression has to compile in both, otherwise it is a load error
  ([rejected](../examples/rejected/pattern-in-one-dialect.map)). The engine does the test in
  PostgreSQL when a class is registered (`addIriClass`).
- That it means the same in both is up to the author. `(?U)\w+` compiles in both, but matches `é`
  only in Java, so one IRI would be a member in a query and none in a row. The loader does not
  look for such differences.

Rules for the width, from what the engine does with it:

| Rule | Because |
| --- | --- |
| A value that does not fit the width is written without padding: negative, or 10ⁿ and more for `{c%n}` | the engine pads with `lpad`, which cuts a longer text to *n* characters: with `%3`, 123 and 1234 both give `…/123`; with `%4+`, -12345 and -12399 both give `…/-123` |
| `{c%n+}` needs *n* below the digits of the type's largest value (`int2` ≤ 4, `int4` ≤ 9, `int8` ≤ 18) | with *n* digits or fewer in every value it would be an exact width, `{c%n}`. The loader checks it: the engine does so only when it makes the pattern itself ([rejected](../examples/rejected/minimal-width-too-large.map)) |
| *n* is 1 or more, written without a sign | the sign of the engine's length encodes exact/minimal; `%-5` or `%0` would only confuse it ([invalid](../examples/invalid/signed-width.map)) |
| A width only on an integer placeholder | for a string the engine's length is a fixed length without padding, and a minimal one is ignored; a string's shape is its `PATTERN` ([rejected](../examples/rejected/width-on-string.map)) |

The rendering is a small subclass of `IntegerUserIriClass` in this module that
overrides `generateFunction` (and the order columns, which rely on the fixed
length): `CASE WHEN c >= 0 AND c < 10ⁿ THEN lpad(…) ELSE c::varchar END`, the same
for `%n` and `%n+`. The two differ in what they parse back:

| Value | `{c}` | `{c%3}` | `{c%3+}` |
| --- | --- | --- | --- |
| 12 | `12`, member | `012`, member | `012`, member |
| 1234 | `1234`, member | `1234`, **no member** | `1234`, member |
| -5 | `-5`, member | `-5`, **no member** | `-5`, member |

For `{c}` and `{c%n+}` every value of the column is a member. The engine's own
pattern knows no negative numbers, so the loader passes one that adds the canonical
negatives of the SQL type (the `pattern` argument of the constructor). The engine then takes
membership from this pattern alone, so it admits only numbers of the SQL type, padded as the
class writes them. `{c%n}` is
the author's promise that all values fit: the engine then cuts exactly *n*
characters out of the IRI, which is why it is cheaper
([Q34](q34-values-without-a-term.md) on a value that does not).

Rules for a lookup `{c->t(from,to)}`:

| Rule | Because |
| --- | --- |
| `from` and `to` are each a key of `t` and NOT NULL in the catalog | with two rows for one id the engine's subquery fails; with two ids for one text, one IRI means two values |
| `t` is a table, not a `VIEW` | the engine's class takes a `DatabaseTable` |
| A name that is not in lower case is quoted, `{id->geo."Countries"("Id",qid)}` ([Q16](q16-column-names.md)); no space, `:`, `<`, `{` or `}` in it | a placeholder is one token, and without these characters it cannot take in a graph of the target, `ex:g{<a><b><c>}` |
| A mapped value with no row in `t` gives no triple ([Q34](q34-values-without-a-term.md)) | there is no text to make the IRI from |
| `PATTERN` at the parameter describes the looked-up text, not the stored value | that is what the engine's pattern matches; production uses it (`[A-Z]{14}` over an `int4` column) |
| No width together with a lookup ([rejected](../examples/rejected/lookup-with-width.map)) | the looked-up text is not padded; its length belongs in `PATTERN` |

## Why

- Exact and minimal width map onto the sign of `IntegerUserIriClass.length`;
  the exact one is cheaper to parse back (Google Doc).
- "One IRI is one value" is kept by the class itself, so it holds for the results
  of procedures and functions too, which have no quad mapping to put a condition
  on.
- No encoding: the engine's classes insert values as is, and `PATTERN` keeps them
  IRI-safe. The one exception is a separator inside a string of a template with
  several placeholders ([Q3](q03-template-iri-class.md)).

## Still open

- Whether the two keys should be an error or a warning. Of the 17 lookups of the production
  configurations 16 have both. `molmedb.substance_bases.identifier` is neither unique nor NOT
  NULL in the catalog, and 10 classes look it up, so they would not load. Either the database
  gets the constraints, if the data keep them, or the rule becomes a warning and the author
  answers for the data.

## History

- 2026-12-05 · Google Doc, p. 2: `{column%5}` pads to exactly 5, `{column%5+}` to at least 5; the exact width is cheaper to parse back.
- 2026-12-06 · Proposed: `PATTERN` for string parts, no percent-encoding (Phase 1: a decoding inverse cannot use an index).
- 2026-12-26 · Proposed after checking `IntegerUserIriClass`: the range condition for `%n`, the bound for `%n+`, an unsigned width, width on integers only.
- 2026-12-26 · Proposed after the review of the PR: values that do not fit are written unpadded instead of being filtered (a condition misses procedure results, and `%n+` had none); the rules for lookups.
- 2026-12-26 · Proposed after the second review of the PR: the upper bound for `%n+` too (without it `lpad` cut 1234 to 123 again), negative numbers as members of `{c}` and `{c%n+}`.
- 2026-12-26 · Proposed after the fourth review of the PR: quoted names in a lookup, no `<` or `:` in a placeholder (a graph written without spaces was read as a template); the loader, not the engine, checks the minimal width.
- 2026-12-27 · I asked: is a value missing from the lookup table not rather the engine's to solve than the language's? Proposed from it, after trying the engine's classes: the engine leaves out a value without an IRI and writes misfit numbers whole; the loader's rules stay until then.
- 2026-12-29 · I asked whether the language covers all production mappings. Found by converting them: 16 of 17 lookups have both keys; error or warning left open.
- 2026-12-30 · Proposed after the fifth review of the PR: names of parameters differ and each is in the template exactly once; a `PATTERN` holds for the whole value and has to compile in Java and in PCRE2.
- 2026-12-30 · What happens to a value without an IRI, and whether the engine should solve it, moved to Q34, after the fifth review of the PR.
- 2026-12-30 · Proposed: no `PATTERN` on an integer without a lookup; the item did not say what it would do. In the converted production all 15 classes with one have a lookup.
- 2026-12-30 · Proposed after the sixth review of the PR: no anchors and lookarounds in a `PATTERN`. Tried on the engine: a class with `^[A-Z]+$` did not match its own IRIs.
