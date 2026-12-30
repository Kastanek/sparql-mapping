---
id: Q5
title: Enum, list, generic, custom classes
status: leaning
topic: iri
depends: D3, Q1, Q25
question: How are the IRI classes that are not templates written?
summary: Declarative `ENUM`, `IN`, `FUNCTION … MATCHING`; `JAVA` only for custom classes.
origin: google-doc, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Every non-template class in Java | one mechanism | Java for what is only data |
| **Declarative bodies, Java as the fallback** | no code for enum, list, generic | more syntax |

## Proposal

```map
IRI CLASS ex:role(code varchar)  ENUM { 'dev' -> ex:Developer, 'mgr' -> ex:Manager }
IRI CLASS ex:term(iri varchar)   IN onto.terms(iri)
IRI CLASS ex:pair(x int4, y int4)
    FUNCTION chem.pair_iri MATCHING "http://example\\.org/pair/[0-9]+_[0-9]+" CHECK IF MATCH
IRI CLASS ex:mine(x int2, y int4) JAVA "com.example.MyClass"("http://example.org/my/")
```

| Written | Engine |
| --- | --- |
| `ENUM { … }` | `EnumUserIriClass` |
| `IN t(col)` | `ListUserIriClass` |
| `FUNCTION f MATCHING "…" [CHECK IF [NOT] MATCH]` | `GenericUserIriClass`, `SqlCheck` (default `NEVER`) |
| `JAVA "C"("arg", …)` | any `UserIriClass` ([Q25](q25-java-references.md)) |

- `ENUM` and `IN` take exactly one parameter
  ([rejected](../examples/rejected/enum-two-parameters.map),
  [rejected](../examples/rejected/list-two-parameters.map)): an entry gives one value for an IRI, and
  the listed column holds whole IRIs. `FUNCTION` and `JAVA` take their parameters in the order
  written. The names differ in every class, as in a template ([Q4](q04-placeholder-syntax.md)).
- `ENUM` keeps its entries in the order written, and an IRI may stand in it
  only once ([rejected](../examples/rejected/enum-repeated-iri.map)): the engine keys the
  entries by IRI, so one of the two would be lost.
  A value may stand in it only once too
  ([rejected](../examples/rejected/enum-repeated-value.map)): a query for the
  second IRI would find rows that print as the first. Values are compared after the
  conversion to the SQL type: over `int4`, `'1'` and `'01'` are one value
  ([rejected](../examples/rejected/enum-same-number.map)).
- A mapped value outside the class gives no triple. The engine would bind the term
  to a NULL IRI (`ENUM`) or to an IRI no query can ask for (`IN`), so the loader
  adds a condition to the quad mapping: `c = v1 OR c = v2 …` for `ENUM`,
  `c IN (SELECT col FROM t)` as an expression for `IN`, unless a foreign key to
  `t(col)` ensures it. The class and the condition of an `ENUM` get each value in one form,
  as the engine compares constants by their text ([Q7](q07-constant-arguments.md)).
- `IN` takes a table, not a `VIEW`, and a `varchar` parameter, as the engine's
  class does.
- `MATCHING` describes the whole IRI. As for a `PATTERN` ([Q4](q04-placeholder-syntax.md)), the
  expression has to compile in Java and in PCRE2, and the author answers for its meaning the
  same in both.
- `FUNCTION s.f` also needs the inverse functions in the database, which the
  engine finds by name: `s.f_inverse` for one column, `s.f_inv1` … `s.f_invN`
  for several (`example.twointiri_inv1`, `_inv2` in `r2r-mapping-example`).

## Why

These engine classes take only data (values, a table, a function and a regex);
Java stays for classes with logic of their own, as `MyUserIriClass` in
`r2r-mapping-example`.

## Still open

- Whether the engine itself should give no triple for a value outside `ENUM` or `IN`: the same
  question as for a lookup without a row ([Q4](q04-placeholder-syntax.md)). The loader's condition
  would then go.
- Until then, the result of a procedure has no quad mapping to put the condition on: the SQL
  function has to return only values of the class ([Q21](q21-procedures.md)).

## History

- 2026-12-05 · Google Doc, p. 2: where a template is not enough, the definition refers to a Java class.
- 2026-12-05 · Proposed: declarative syntax for the engine's built-in kinds, Java only for custom classes.
- 2026-12-06 · Proposed: `ENUM`, `IN`, `FUNCTION … MATCHING` in grammar v0.1.
- 2026-12-26 · Proposed after checking the engine's classes: `ENUM` order and unique IRIs, the names of the inverse functions.
- 2026-12-26 · Proposed after the review of the PR: unique `ENUM` values, no triple for a value outside `ENUM` or `IN`.
- 2026-12-26 · Proposed after the fourth review of the PR: `ENUM` values compared after conversion, and written in one form.
- 2026-12-27 · Proposed from my question at Q4: a value outside `ENUM` or `IN` is rather the engine's to leave out; results of procedures, which the condition does not reach, named.
- 2026-12-30 · Proposed after the fifth review of the PR: one parameter for `ENUM` and `IN`; `MATCHING` holds for the whole IRI and has to compile in Java and in PCRE2.
