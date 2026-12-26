---
id: Q28
title: The default graph
status: leaning
topic: sources
depends: D2, Q31
question: Is a triple mapped in `GRAPH g { … }` also in the default graph?
summary: Yes, the default graph is the union of all graphs, as the engine has it by default; the deployment may switch it off.
origin: proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| As in TriG: only what is written outside `GRAPH` | the document reads as TriG | a query without `GRAPH` finds nothing of a mapping that uses named graphs |
| **The union of all graphs** | the engine's default; queries need not know the graphs | differs from TriG |

## Proposal

```map
MAPPING TARGET GRAPH ex:hr { ex:person(id) a ex:Person . } SOURCE hr.people
# SELECT * { ?p a ex:Person }                    finds it
# SELECT * { GRAPH ex:hr { ?p a ex:Person } }    finds it
```

- The loader passes `autoAddToDefaultGraph = true` to the configuration. Whether the
  union is served is a deployment setting ([Q31](q31-settings-in-deployment.md)), not
  part of the document.
- A triple whose graph is NULL is in no graph, so not in the default one either; the
  loader adds the condition ([Q13](q13-partial-null.md)).
- A triple mapped into two named graphs is in the union twice
  ([Q29](q29-duplicate-triples.md)).

## Why

The production configurations and `r2r-mapping-example` use the engine's default, the
union. SPARQL leaves the default graph of a dataset to the service.

## Still open

Whether the departure from TriG is acceptable, and the name of the deployment
setting. The supervisor's call.

## History

- 2026-12-26 · Proposed after the review of the PR: the design did not say it.
