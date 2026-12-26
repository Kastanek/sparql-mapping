---
id: Q7
title: Constants and expressions as arguments
status: leaning
topic: terms
depends: D3
question: May a mapped term take a constant or an SQL expression besides columns?
summary: "Yes, typed by the class: `ontology:resource(7, chebi)`, `xsd:string($$ coalesce(a, b) $$)`."
origin: note, proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Columns only (the note leans here) | arguments are names, nothing else | the source becomes SQL, a virtual table without the catalog's facts; a procedure result has no source to put the constant in |
| Constants only | covers procedures | computed columns still need SQL |
| **Constants and expressions** | the source stays a table | an SQL snippet inside a target |

## Proposal

```map
ontology:resource(7, chebi) rdfs:subClassOf chebi:restriction(id) .      # a constant
chembl:compound(id) rdfs:label xsd:string($$ coalesce(pref_name, chembl_id) $$) .   # an expression
```

| Argument | Engine |
| --- | --- |
| a column | `TableColumn`, cast when needed ([Q30](q30-column-types.md)) |
| a constant (`7`, `'x'`, `true`, `int2 '7'`) | `ValueColumn` of the type the class has at that position |
| `$$ expression $$` | `ExpressionColumn`, written `(expression)::type` with that type |

- The type comes from the class. A constant that is no value of it, or is typed
  otherwise, is a load error
  ([rejected](../examples/rejected/constant-of-another-type.map)).
- An expression names the columns of a single-table source. In a join it is a load
  error in v1: the engine's expression cannot be qualified by a table.
- In the result of a procedure ([Q21](q21-procedures.md)) a field or a constant may
  stand, not an expression: the engine takes only these two.
- A fixed zone or language tag stays a selector: `xsd:date@Z(born)`
  ([Q6](q06-parametrised-literals.md)).

## Why

- The note allows forbidding constants because "such a constant can always be part
  of the source select". That holds for mappings, at a price, but not for
  procedures, which have no source: the integrated SACHEM procedures return
  `ontology:resource('7'::smallint, chebi)`.
- Production passes a constant to an IRI class about 80 times and an expression to a
  literal class about 70 times. As SQL sources these tables would lose their keys,
  statistics and the foreign keys pointing at them.
- An expression keeps the table but is not free: the engine does not match it with
  keys and foreign keys, so a join on that term is not simplified.

## Still open

The note leans towards columns only. The supervisor's call, with the counts above.

## History

- 2026-12-05 · Supervisor's note, p. 3: `xsd:date(d, '0'::int4)` can be forbidden, “such a constant can always be part of the source select”. The proposal followed it.
- 2026-12-26 · Proposed after the review of the PR, against the note's leaning: constants and expressions allowed, since procedure results and many production tables need them.
