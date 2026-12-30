---
id: Q34
title: Values without a term
status: leaning
group: now
order: 9
topic: terms
depends: Q3, Q4
question: What happens to a value for which its class has no IRI or literal?
summary: "No term, no triple. A value that has a term, but breaks a promise of the declaration, keeps its triple, though no query finds it by that term. The loader ensures it until the engine does."
origin: me, proposal
---

## Context

A column may hold a value its class is not made for: a number missing in the lookup table, a code
the `ENUM` does not list, seven digits for `{id%6}`. The engine tests only the stored columns, not
the term made from them, and reports nothing
([what each class does](../engine-analysis.md#values-a-class-cannot-represent)).

## Options

| Option | For | Against |
| --- | --- | --- |
| Leave it to the engine as it is | nothing to do | a term bound to a NULL IRI, which even `COUNT` counts |
| Fail the query | nobody overlooks the value | one bad row stops queries that ask for other rows |
| Drop the triple always | one rule | a template needs an expression among the conditions, which stops the engine from dropping a join over a foreign key |
| **Drop it only where there is no term** | a condition only where it is needed | the author learns of a broken promise only by looking |

## Proposal

| Class and value | In a mapping | In the result of a procedure | A constant without a `SOURCE` |
| --- | --- | --- | --- |
| lookup `{id->t(a,b)}`, no row in `t` ([Q4](q04-placeholder-syntax.md)) | no triple; the loader adds `c IN (SELECT a FROM t)` | unbound, but taken for bound ([Q21](q21-procedures.md)) | a load error ([Q26](q26-constant-mappings.md)) |
| `ENUM`, a value it does not list ([Q5](q05-other-iri-classes.md)) | no triple; the loader adds `c = v1 OR c = v2 …` | the same | a load error |
| `IN t(c)`, an IRI not in `t` ([Q5](q05-other-iri-classes.md)) | no triple; the loader adds `c IN (SELECT c FROM t)` | an IRI no query finds | a load error |
| `{n%6}`, a longer or a negative number ([Q4](q04-placeholder-syntax.md)) | the triple stays, the IRI is written unpadded and no query finds it | the same | a load error |
| `PATTERN`, a value that does not match ([Q4](q04-placeholder-syntax.md)) | the triple stays, its IRI is still no other tuple's, no query finds it | the same | a load error |
| a character no IRI can hold (a space, `<`) | the triple stays, the value is written as it is, no query can name such an IRI | the same | a load error |
| a literal class, a value outside its datatype: 1.5 in `xsd:integer` ([Q30](q30-column-types.md)), a zone of 90 seconds ([Q6](q06-parametrised-literals.md)) | the triple stays with a literal that is not valid | the same | a load error ([Q7](q07-constant-arguments.md)) |

- The conditions go to the quad mapping. The loader leaves out the one with `IN (SELECT …)` where a
  foreign key ensures the row.
- A procedure has no quad mapping to put a condition on, so its SQL function has to return only
  values of the class.
- In no case do two rows share an IRI: that the class ensures itself
  ([Q3](q03-template-iri-class.md)).
- An incomplete term, with NULL in one of its columns, is another matter ([Q13](q13-partial-null.md)).

## Why

- A lookup and an `ENUM` have nothing to show for such a value, and `IN` lists its IRIs on purpose.
  A width and a `PATTERN` are promises of the author about the data. The row that breaks one is
  still a row, and seeing it is how the author finds out.
- No condition where the term exists: it would miss the results of procedures, and an expression
  among the conditions stops the engine from dropping a join over a foreign key.

## Still open

- Whether the engine should solve this rather than the language. Proposed: yes.
  - A mapped value whose IRI comes out NULL gives no triple. For a lookup the engine can leave
    the test out where a foreign key ensures the row, as it knows the keys.
  - `IntegerUserIriClass` writes a value that does not fit without padding, and its own pattern
    takes negative numbers.

  This would hold for mappings written in Java and for the results of procedures too. The rules
  above stay until then, so the language does not wait for the engine, and go once it does the
  same. Against: the engine may leave it to the author that the data fit the class; then its
  documentation should say so. The supervisor's call.
- What a broken promise does: whether the triple should stay, as proposed, or go. The supervisor's
  call.

## History

Until 2026-12-30 answered in parts in Q3, Q4, Q5, Q21 and Q30.

- 2026-12-26 · Proposed after the review of the PR: values that do not fit a width are written unpadded instead of being filtered, as a condition misses the results of procedures (Q4); no triple for a value outside `ENUM` or `IN` (Q5).
- 2026-12-26 · Proposed after the second review of the PR: the promises of a declaration are listed (Q3).
- 2026-12-27 · I asked: is a value missing from the lookup table not rather the engine's to solve than the language's? Proposed from it, after trying the engine's classes: the engine leaves out a value without an IRI and writes misfit numbers whole; the loader's rules stay until then. The same for `ENUM`, `IN` and the results of procedures (Q5, Q21).
- 2026-12-30 · Proposed after the fifth review of the PR: one item for all classes, as a comment in one of the five would have left the others contradicting it. New is only that a constant which breaks a `PATTERN` or a width is a load error.
