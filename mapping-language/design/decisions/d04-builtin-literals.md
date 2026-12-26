---
id: D4
title: Built-in literal classes
status: decided
topic: literals
depends: D3
summary: Literal classes are built in, `xsd:string(fname)` needs no definition.
origin: note
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Declare every literal class before use | uniform with IRI classes | the declaration only repeats the datatype |
| **Built in, named by the datatype** | `xsd:string(fname)` just works | parametrised classes need a selector ([Q6](q06-parametrised-literals.md)) |

## Decision

Every literal class of the engine is usable without a declaration.

```map
ex:person(id) foaf:name xsd:string(name) ;
              ex:age    xsd:int(age) .
```

## Why

Supervisor's note, point 5. User-defined literal classes are declared
([Q22](q22-user-datatypes.md), [Q23](q23-subset-literal-classes.md)).

## History

- 2026-12-05 · Supervisor's note, p. 2: `xsd:string(fname)` must work without defining `xsd:string` first. Recorded as decided.
- 2026-12-12 · Proposed: user-defined literal classes as statements of their own (Q22, Q23).
